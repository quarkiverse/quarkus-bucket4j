package io.quarkiverse.bucket4j.runtime;

import static io.quarkiverse.bucket4j.runtime.RateLimiterRuntimeConfig.Limit.RefillSpeed.GREEDY;
import static io.quarkiverse.bucket4j.runtime.RateLimiterRuntimeConfig.Limit.RefillSpeed.INTERVAL;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BandwidthBuilder;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConfigurationBuilder;
import io.quarkiverse.bucket4j.runtime.RateLimiterRuntimeConfig.Bucket;
import io.quarkiverse.bucket4j.runtime.RateLimiterRuntimeConfig.Limit;
import io.quarkiverse.bucket4j.runtime.resolver.IdentityResolver;

/**
 * Builds the {@link BucketPodStorage} at runtime init. Called from the {@code BucketPodStorage} service registered by
 * the deployment processor through the Quarkus {@code ServiceRegistrar}.
 */
public final class BucketPodStorageFactory {

    /** Position of the class name in a registration entry. */
    public static final int CLASS_NAME = 0;
    /** Position of the method name in a registration entry. */
    public static final int METHOD_NAME = 1;
    /** Position of the bucket key in a registration entry. */
    public static final int BUCKET = 2;
    /** Position of the identity resolver class name ({@code ""} when not set) in a registration entry. */
    public static final int IDENTITY_RESOLVER = 3;
    /** Position of the first parameter type in a registration entry; the remaining entries are parameter types. */
    public static final int FIRST_PARAMETER_TYPE = 4;

    private BucketPodStorageFactory() {
    }

    /**
     * @param config the runtime configuration
     * @param registrations one entry per {@code @RateLimited} check, each a list of strings laid out as described by the
     *        index constants of this class. Plain strings are used so the list can be captured by the service lambda.
     */
    public static BucketPodStorage create(RateLimiterRuntimeConfig config, List<List<String>> registrations) {
        Map<MethodDescription, List<BucketPod>> pods = new HashMap<>();
        // BucketConfiguration is immutable, so build it once per bucket key and share it between pods.
        Map<String, BucketConfiguration> configurations = new HashMap<>();
        for (List<String> registration : registrations) {
            MethodDescription description = new MethodDescription(registration.get(CLASS_NAME),
                    registration.get(METHOD_NAME),
                    registration.subList(FIRST_PARAMETER_TYPE, registration.size()).toArray(new String[0]));
            String identityResolver = registration.get(IDENTITY_RESOLVER);
            pods.computeIfAbsent(description, k -> new ArrayList<>())
                    .add(getBucketPod(config, configurations, description, registration.get(BUCKET),
                            identityResolver.isEmpty() ? null : identityResolver));
        }
        // A method may be intercepted without a bucket registered for it, e.g. a
        // method inherited from a super class under a class-level @RateLimited.
        // Such methods must proceed unlimited rather than fail with an NPE (#154).
        return methodDescription -> pods.getOrDefault(methodDescription, List.of());
    }

    /**
     * Encodes a check as a registration entry for {@link #create(RateLimiterRuntimeConfig, List)}.
     */
    public static List<String> registration(MethodDescription description, String bucket, String identityResolver) {
        List<String> entry = new ArrayList<>(FIRST_PARAMETER_TYPE + description.getParameterTypes().length);
        entry.add(description.getClassName());
        entry.add(description.getMethodName());
        entry.add(bucket);
        entry.add(identityResolver == null ? "" : identityResolver);
        entry.addAll(Arrays.asList(description.getParameterTypes()));
        return List.copyOf(entry);
    }

    private static BucketPod getBucketPod(RateLimiterRuntimeConfig config, Map<String, BucketConfiguration> configurations,
            MethodDescription methodDescription, String key, String identityResolverClassName) {
        Bucket bucketConfig = config.buckets().get(key);
        if (bucketConfig == null) {
            throw new IllegalStateException("missing limits config for " + key);
        }
        BucketConfiguration bucketConfiguration = configurations.computeIfAbsent(key, k -> {
            ConfigurationBuilder builder = BucketConfiguration.builder();
            for (Limit limit : bucketConfig.limits()) {
                builder.addLimit(createBandwidth(limit));
            }
            return builder.build();
        });
        String id = bucketConfig.shared() ? key : key + methodDescription.hashCode();
        try {
            return new BucketPod(id, bucketConfiguration,
                    (Class<? extends IdentityResolver>) Thread.currentThread().getContextClassLoader()
                            .loadClass(Optional.ofNullable(identityResolverClassName).orElse(bucketConfig.identityResolver())));
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }

    }

    private static Bandwidth createBandwidth(Limit limit) {
        BandwidthBuilder.BandwidthBuilderRefillStage refillStage = Bandwidth.builder()
                .capacity(limit.permittedUses());
        BandwidthBuilder.BandwidthBuilderBuildStage stageBuilder;
        Limit.RefillSpeed refillSpeed = limit.refillSpeed();
        if (refillSpeed == GREEDY) {
            stageBuilder = refillStage
                    .refillGreedy(limit.permittedUses(), limit.period());
        } else if (refillSpeed == INTERVAL) {
            stageBuilder = refillStage
                    .refillIntervally(limit.permittedUses(), limit.period());
        } else {
            throw new IllegalArgumentException();
        }
        if (limit.initialTokens().isPresent()) {
            stageBuilder = stageBuilder.initialTokens(limit.initialTokens().get());
        }
        return stageBuilder.build();
    }
}
