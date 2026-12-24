# BeanShell for Android

BeanShell 的 Android library fork，为 Android 环境提供 Java 脚本解释执行能力，增加 Dex 动态加载适配。

## 快速开始

通过 JitPack 引入，版本号见仓库 [Releases](https://github.com/xunyyds/BeanShell/releases) 或 [Tags](https://github.com/xunyyds/BeanShell/tags)：

在项目 `settings.gradle.kts` 中添加 JitPack 仓库：

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

在模块 `build.gradle.kts` 中添加依赖（将 `<version>` 替换为对应版本号）：

```kotlin
dependencies {
    implementation("com.github.xunyyds:BeanShell:<version>")
}
```

```java
Interpreter interpreter = new Interpreter();
Object result = interpreter.eval("1 + 2");
```

自行构建：

```shell
./gradlew assembleRelease
```

产物为 Android AAR。环境要求（minSdk、JDK、依赖版本）以 `build.gradle.kts` 为准。

## 核心功能

- Dex/外部 ClassLoader 注册与加载，脚本动态类 DEX 化
- 运行期自动选择 DEX 或原始字节码
- Lambda 活引用捕获、嵌套 this 委派，支持 Kotlin 方言适配
- 宿主可通过 `BshMethod(Method, Object)` 以反射方法注册 API 供脚本调用
- 数值语义与上游 BeanShell 一致

## 注意事项

- AST 节点缓存非完全线程安全，建议每个脚本环境独立一个 Interpreter。
- 不含桌面模块：无 AWT/Swing Console、无 JSR-223 ScriptEngineFactory。
- 许可：Apache License 2.0，见 LICENSE 与 NOTICE。

## 致谢

- [beanshell/beanshell](https://github.com/beanshell/beanshell)：上游 BeanShell 项目，本仓库基于其源码
- [@oneQAQone](https://github.com/oneQAQone)：Lambda 与 Kotlin 方言适配等核心功能由其亲自实现
- [JakeWharton/dalvik-dx](https://github.com/JakeWharton/dalvik-dx)：Dex 字节码转换
- [JavaCC](https://javacc.github.io/javacc/)：语法解析器生成
