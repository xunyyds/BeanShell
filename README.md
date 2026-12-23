# BeanShell

Java 动态脚本引擎 BeanShell 的独立维护版本，面向在 JVM 与 Android 上用脚本扩展宿主程序的通用场景。

本仓库是 [beanshell/beanshell](https://github.com/beanshell/beanshell) 的 fork，保留上游完整 Git 历史，`upstream` 远程分支指向原始项目。

## 快速开始

```kotlin
dependencies {
    implementation("com.github.xunyyds:BeanShell:1.0.1")
}
```

包名保持 `bsh.*` 不变，与上游写法完全一致，使用方代码里的 `import bsh.*` 无需修改。

```java
Interpreter interpreter = new Interpreter();
interpreter.eval("greeting = \"hello from script\";");
System.out.println(interpreter.get("greeting"));
```

JitPack 会在首次请求时自动构建，无需任何额外配置。发布到 GitHub Packages 或 Maven Central 时坐标为 `io.github.xunyyds:BeanShell:1.0.1`。

## 环境要求

| 项 | 要求 |
| --- | --- |
| JDK | 21 |
| Android | minSdk 26 |
| 依赖 | `com.jakewharton.android.repackaged:dalvik-dx`（由本库自动传递依赖） |

混淆规则已通过 AAR 的 consumer rules 下发，`bsh.**` 全部成员默认保留，使用方无需再写 keep 规则。

## 相对上游的改动

以下改动源自实际项目需求（首个使用方是 QFun 框架），在此公开维护，供更多使用方直接取用。

| 改动 | 说明 |
| --- | --- |
| 代码重构 | 全量统一代码风格，成员顺序与声明重排，`Interpreter.VERSION` 改为硬编码常量 |
| 精简 | 移除仅桌面环境可用的 JSR-223 引擎、Servlet、AWT 控制台等模块及其配套资源 |
| 解析器入库 | JavaCC 生成的解析器源码直接提交并手工修改，构建过程不重新生成 |
| 动态注册 Activity | 脚本运行时可向宿主注册方法，见 `BSHAllocationExpression` |
| Lambda 支持 | 新增 `BshLambda` 与 `BSHLambdaExpression`，修复 Lambda 变量捕获的 final 限制与嵌套环境 `this` 指代错误，并做性能优化 |
| 类加载器重构 | 改为星型架构并引入缓存，解决链式递归导致的性能卡顿，见 `BshScriptClassLoader`、`BshLoaderManager` |
| 缓存并发修复 | 用 `util/ValueReferenceMap` 取代 `util/ReferenceCache`，修复并发失效导致的空指针崩溃 |
| 数值语义修复 | 新增 `NumericLiterals`，修复十六进制字面量解析与整数溢出计算 |
| 长字符串修复 | 新增 `AbstractCharStream`，修复超长字符串定义时的解析异常 |
| Android 适配 | 适配 `minSdk 26`、Java 21，依赖 `dalvik-dx` 完成字节码到 DEX 的转换 |

上游的完整测试套件未迁移到本仓库，仍保留在上游项目；本仓库只维护 `src/test/java/bsh` 下的数值语义回归测试。

## 目录结构

```
src/main/java/bsh/        BeanShell 源码，包名 bsh
src/test/java/bsh/        单元测试
consumer-rules.pro        消费方混淆规则，保留 bsh.** 全部成员
build.gradle.kts          Android library 模块定义与发布配置
```

## 参与构建

```bash
./gradlew.bat assembleRelease      # 产物 build/outputs/aar/BeanShell-release.aar
./gradlew.bat testDebugUnitTest   # 单元测试
```

需要 JDK 21，构建工具为 Gradle 9.9.4 与 AGP 9.5.3。不使用上游的 ant 与 maven 构建脚本，因为它们会在构建时重新生成解析器，覆盖手工修改过的解析器源码。发布流程见 [RELEASING.md](RELEASING.md)。

## 许可与来源

- 上游项目：BeanShell Scripting for Java，作者 Patrick Niemeyer，版权归 Apache 软件基金会
- 许可协议：Apache License 2.0，完整的 `LICENSE` 与 `NOTICE` 文件保留在仓库根目录，源码文件头的版权声明未做任何删改
- 基线版本：上游 commit `eee36c8`（2024-08-10，3.0.0 开发期），源码中 `bsh/Interpreter.VERSION` 保留 `3.0.0-eee36c8` 以标明来源
- 本仓库在基线之上做了二次开发，依据 Apache-2.0 协议要求，变更内容记录在 `NOTICE` 与本文档中
