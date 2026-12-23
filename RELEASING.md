# 发布流程

## 版本号

版本号写在 `build.gradle.kts` 的 `version` 字段，与 Git tag 一一对应，例如 `1.0.0` 对应 tag `1.0.0`。

## JitPack

`com.github.xunyyds:BeanShell:<版本号>` 由 JitPack 依据 tag 自动构建，无需额外操作。推送新 tag 后，首次请求该坐标时 JitPack 会触发一次构建，构建日志见 `https://jitpack.io/com/github/xunyyds/BeanShell/<版本号>/build.log`。

## GitHub Packages

```bash
export GITHUB_USER=<用户名>
export GITHUB_TOKEN=<有 write:packages 权限的令牌>
./gradlew.bat publishReleasePublicationToGitHubRepository
```

## Maven Central

```bash
export SONATYPE_USERNAME=<用户名>
export SONATYPE_PASSWORD=<密码>
export SIGNING_KEY=<PGP 私钥>
export SIGNING_PASSWORD=<PGP 口令>
./gradlew.bat publishReleasePublicationToCentralRepository
```

## 本地验证

```bash
./gradlew.bat publishReleasePublicationToLocalRepository
```

产物落在 `build/maven-repo/io/github/xunyyds/beanshell/<版本号>/`，包含 AAR、sources jar、POM 与 Gradle module metadata。

artifactId 固定为小写 `beanshell`，因为 GitHub Packages 与 Maven Central 均不接受含大写字母的 artifactId；JitPack 的坐标由仓库名决定，保持 `com.github.xunyyds:BeanShell:<版本号>`。
