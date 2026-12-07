package io.quarkiverse.bucket4j.deployment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Priorities;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.AnnotationValue;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;

import io.quarkiverse.bucket4j.runtime.BucketPodStorage;
import io.quarkiverse.bucket4j.runtime.BucketPodStorageFactory;
import io.quarkiverse.bucket4j.runtime.DefaultProxyManagerProducer;
import io.quarkiverse.bucket4j.runtime.MethodDescription;
import io.quarkiverse.bucket4j.runtime.RateLimitException;
import io.quarkiverse.bucket4j.runtime.RateLimitExceptionMapper;
import io.quarkiverse.bucket4j.runtime.RateLimited;
import io.quarkiverse.bucket4j.runtime.RateLimitedInterceptor;
import io.quarkiverse.bucket4j.runtime.RateLimiterRuntimeConfig;
import io.quarkiverse.bucket4j.runtime.resolver.ConstantResolver;
import io.quarkiverse.bucket4j.runtime.resolver.IdentityResolver;
import io.quarkiverse.bucket4j.runtime.resolver.IpResolver;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.UnremovableBeanBuildItem;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.resteasy.common.spi.ResteasyJaxrsProviderBuildItem;
import io.quarkus.resteasy.reactive.spi.ExceptionMapperBuildItem;

class Bucket4jProcessor {

    public static final DotName RATE_LIMITED_INTERCEPTOR = DotName.createSimple(RateLimitedInterceptor.class.getName());
    public static final DotName RATE_LIMITED = DotName.createSimple(RateLimited.class.getName());
    public static final DotName IDENTITY_RESOLVER = DotName.createSimple(IdentityResolver.class.getName());

    private static final String FEATURE = "bucket4j";

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    AdditionalBeanBuildItem caffeineProxyManager() {
        return AdditionalBeanBuildItem.unremovableOf(DefaultProxyManagerProducer.class);
    }

    @BuildStep
    AdditionalBeanBuildItem interceptorBinding() {
        return AdditionalBeanBuildItem.unremovableOf(RateLimitedInterceptor.class);
    }

    @BuildStep
    AdditionalBeanBuildItem constantResolver() {
        return AdditionalBeanBuildItem.unremovableOf(ConstantResolver.class);
    }

    @BuildStep
    void exceptionMapper(BuildProducer<ResteasyJaxrsProviderBuildItem> resteasyJaxrsProviderBuildItemBuildProducer,
            BuildProducer<ExceptionMapperBuildItem> exceptionMapperBuildItemBuildProducer) {

        resteasyJaxrsProviderBuildItemBuildProducer
                .produce(new ResteasyJaxrsProviderBuildItem(RateLimitExceptionMapper.class.getName()));
        exceptionMapperBuildItemBuildProducer
                .produce(new ExceptionMapperBuildItem(RateLimitExceptionMapper.class.getName(),
                        RateLimitException.class.getName(), Priorities.USER + 100, false));

    }

    @BuildStep
    void ipResolver(Capabilities capabilities, BuildProducer<AdditionalBeanBuildItem> additionalBeans) {
        if (capabilities.isPresent(Capability.VERTX_HTTP)) {
            additionalBeans.produce(AdditionalBeanBuildItem.unremovableOf(IpResolver.class));
        }
    }

    @BuildStep
    UnremovableBeanBuildItem unremovableIdentityResolvers() {
        return UnremovableBeanBuildItem.beanTypes(IDENTITY_RESOLVER);
    }

    @BuildStep
    void gatherRateLimitCheck(BeanArchiveIndexBuildItem beanArchiveBuildItem,
            BuildProducer<RateLimitCheckBuildItem> producer) {

        IndexView index = beanArchiveBuildItem.getIndex();
        Collection<AnnotationInstance> instances = index.getAnnotationsWithRepeatable(RATE_LIMITED, index);
        Map<MethodDescription, List<RateLimitCheckBuildItem>> visitedAtMethodLevel = new HashMap<>();
        Map<MethodDescription, List<RateLimitCheckBuildItem>> visitedAtClassLevel = new HashMap<>();

        for (AnnotationInstance instance : instances) {
            AnnotationTarget target = instance.target();
            if (target.kind() == AnnotationTarget.Kind.METHOD) {
                visitMethods(visitedAtMethodLevel, instance, target.asMethod());
            } else if (target.kind() == AnnotationTarget.Kind.CLASS
                    && !RATE_LIMITED_INTERCEPTOR.equals(target.asClass().name())) {
                visitClass(visitedAtClassLevel, instance, target);
            }
        }

        Map<MethodDescription, List<RateLimitCheckBuildItem>> visited = new HashMap<>(visitedAtMethodLevel);
        visitedAtClassLevel.forEach((key, value) -> visited.merge(key, value, (existing, incoming) -> existing));

        visited.values().forEach(producer::produce);

    }

    private void visitClass(Map<MethodDescription, List<RateLimitCheckBuildItem>> visited, AnnotationInstance instance,
            AnnotationTarget target) {
        List<MethodInfo> methods = target.asClass().methods();
        for (MethodInfo methodInfo : methods) {
            visitMethods(visited, instance, methodInfo);
        }
    }

    private void visitMethods(Map<MethodDescription, List<RateLimitCheckBuildItem>> visited, AnnotationInstance instance,
            MethodInfo methodInfo) {
        MethodDescription description = createDescription(methodInfo);
        List<RateLimitCheckBuildItem> rateLimitCheckBuildItems = visited.computeIfAbsent(description, k -> new ArrayList<>());
        rateLimitCheckBuildItems.add(
                new RateLimitCheckBuildItem(description, instance.value("bucket").asString(), getIdentityResolver(instance)));
    }

    @BuildStep
    void createBucketPodStorage(
            ServiceRegistrar registrar,
            List<RateLimitCheckBuildItem> rateLimitChecks,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans) {
        // only plain values (strings, immutable collections) may be captured by the service lambda
        List<List<String>> registrations = rateLimitChecks.stream()
                .map(item -> BucketPodStorageFactory.registration(item.getMethodDescription(), item.getBucket(),
                        item.getIdentityResolver()))
                .toList();

        registrar.forService(BucketPodStorage.class)
                .require(RateLimiterRuntimeConfig.class)
                .onStart((ctx, config) -> BucketPodStorageFactory.create(config, registrations));

        syntheticBeans.produce(
                SyntheticBeanBuildItem.configure(BucketPodStorage.class)
                        .scope(ApplicationScoped.class)
                        .unremovable()
                        .serviceValue(BucketPodStorage.class)
                        .setRuntimeInit()
                        .done());
    }

    private String getIdentityResolver(AnnotationInstance instance) {
        return Optional.ofNullable(instance.value("identityResolver"))
                .map(AnnotationValue::asString)
                .orElse(null);
    }

    private MethodDescription createDescription(MethodInfo method) {
        String[] params = new String[method.parametersCount()];
        for (int i = 0; i < method.parametersCount(); ++i) {
            params[i] = method.parameterType(i).name().toString();
        }
        return new MethodDescription(method.declaringClass().name().toString(), method.name(), params);
    }

}
