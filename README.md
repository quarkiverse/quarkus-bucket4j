<div align="center">
  <div style="display: flex; align-items: center; justify-content: center; gap: 8px;">
    <img src="https://raw.githubusercontent.com/quarkiverse/.github/main/assets/images/quarkus.svg" alt="Quarkus logo" style="height: 70px; width: auto;">
    <img src="https://raw.githubusercontent.com/quarkiverse/.github/main/assets/images/plus-sign.svg" alt="Plus sign" style="height: 70px; width: auto;">
    <img src="docs/modules/ROOT/assets/images/bucket4j-logo.png" alt="Bucket4j logo" style="height: 70px; width: auto;">
  </div>

  <h1>Quarkus Bucket4j</h1>
</div>
<br>

<!-- ALL-CONTRIBUTORS-BADGE:START - Do not remove or modify this section -->
[![All Contributors](https://img.shields.io/badge/all_contributors-3-orange.svg?style=flat-square)](#contributors-)
<!-- ALL-CONTRIBUTORS-BADGE:END -->
[![Version](https://img.shields.io/maven-central/v/io.quarkiverse.bucket4j/quarkus-bucket4j?logo=apache-maven&style=flat-square)](https://search.maven.org/artifact/io.quarkiverse.bucket4j/quarkus-bucket4j)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg?style=flat-square)](https://opensource.org/licenses/Apache-2.0)
[![Build](https://github.com/quarkiverse/quarkus-bucket4j/actions/workflows/build.yml/badge.svg)](https://github.com/quarkiverse/quarkus-bucket4j/actions/workflows/build.yml)
[![Stackoverflow](https://img.shields.io/badge/StackOverflow-bucket4j-chocolate.svg)](https://stackoverflow.com/questions/tagged/bucket4j)

## Overview

[Bucket4j](https://bucket4j.com/) is a Java rate-limiting library based on the token-bucket algorithm. Bucket4j is a thread-safe library that can be used in either a standalone JVM application, or a clustered environment. It also supports in-memory or distributed caching via the JCache (JSR107) specification.

This extension allows you to control the request rate sent to your application by using a dead simple API.

## Getting started

Read the full [Bucket4j documentation](https://docs.quarkiverse.io/quarkus-bucket4j/dev/index.html).

* Create or use an existing Quarkus application
* Add the Bucket4j extension with the [Quarkus CLI](https://quarkus.io/guides/cli-tooling):
```bash
quarkus ext add io.quarkiverse.bucket4j:quarkus-bucket4j
```

Or manually add to pom.xml:

```xml
<dependency>
    <groupId>io.quarkiverse.bucket4j</groupId>
    <artifactId>quarkus-bucket4j</artifactId>
    <version>${bucket4j-quarkus.version}</version>
</dependency>
```

Then annotate the methods (or classes) you want to throttle:

```java
@ApplicationScoped
public class RateLimitedMethods {

    @RateLimited(bucket = "group1")
    public String limited() {
        return "LIMITED";
    }
}
```

```properties
quarkus.rate-limiter.buckets.group1.limits[0].permitted-uses: 10
quarkus.rate-limiter.buckets.group1.limits[0].period: 1S
```

## Compatibility

| Version | Quarkus Version |
| --- | --- |
| ![1.x](https://img.shields.io/maven-central/v/io.quarkiverse.bucket4j/quarkus-bucket4j?versionPrefix=1.&color=cyan) | [![Quarkus](https://img.shields.io/badge/Quarkus-3.0+-purple.svg)](https://github.com/quarkusio/quarkus/releases/tag/3.0.0.Final) |
| ![4.x](https://img.shields.io/maven-central/v/io.quarkiverse.bucket4j/quarkus-bucket4j?versionPrefix=4.&color=cyan) | [![Quarkus](https://img.shields.io/badge/Quarkus-4.0+-purple.svg)](https://github.com/quarkusio/quarkus/releases/tag/4.0.1) |

4.x targets Quarkus 4 and requires JDK 21. If you are still on Quarkus 3, stay on 1.1.x, which is maintained from the `1.x` branch.

## Contributors ✨

Thanks goes to these wonderful people ([emoji key](https://allcontributors.org/docs/en/emoji-key)):

<!-- ALL-CONTRIBUTORS-LIST:START - Do not remove or modify this section -->
<!-- prettier-ignore-start -->
<!-- markdownlint-disable -->
<table>
  <tbody>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="http://loic.pandore2015.fr"><img src="https://avatars.githubusercontent.com/u/10419172?v=4&size=100" width="100px" height="100px" alt="Loïc Hermann"/><br /><sub><b>Loïc Hermann</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-bucket4j/commits?author=rmanibus" title="Code">💻</a> <a href="#maintenance-rmanibus" title="Maintenance">🚧</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://melloware.com"><img src="https://avatars.githubusercontent.com/u/4399574?v=4&size=100" width="100px" height="100px" alt="Melloware"/><br /><sub><b>Melloware</b></sub></a><br /><a href="#maintenance-melloware" title="Maintenance">🚧</a></td>
      <td align="center" valign="top" width="14.28%"><a href="http://blog.omatheusmesmo.dev"><img src="https://avatars.githubusercontent.com/u/99829531?v=4&size=100" width="100px" height="100px" alt="Matheus Oliveira"/><br /><sub><b>Matheus Oliveira</b></sub></a><br /><a href="#maintenance-omatheusmesmo" title="Maintenance">🚧</a></td>
    </tr>
  </tbody>
</table>

<!-- markdownlint-restore -->
<!-- prettier-ignore-end -->

<!-- ALL-CONTRIBUTORS-LIST:END -->

This project follows the [all-contributors](https://github.com/all-contributors/all-contributors) specification. Contributions of any kind welcome!
