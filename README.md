# BeanShell (QFun Android fork)

本仓库是 QFun 使用的 BeanShell 独立 Android library fork，上游基线为 [beanshell/beanshell](https://github.com/beanshell/beanshell) 的 `main` 分支提交 `7f83fdaf1e0e99b26de41dbc6e33bf63bc4926c1`（2026-12-22）。原 fork 基线 `eee36c8` 落后上游 357 个提交，现已整体重建到该新基线。

## 构建与消费

```shell
./gradlew assembleRelease
./gradlew publishReleasePublicationToLocalRepository
```

产物为 Android AAR，本地/GitHub Packages/Maven Central 坐标为 `io.github.xunyyds:beanshell:1.0.1`，JitPack 坐标为 `com.github.xunyyds:BeanShell:1.0.1`（QFun-it 使用后者）。模块 `minSdk = 26`，Java 21 编译，运行期唯一外部依赖为 `com.jakewharton.android.repackaged:dalvik-dx:16.0.1`（Dex 字节码转换），单元测试仅依赖 JUnit 4.13.2 并内置 `org.hamcrest.Matchers` 兼容实现。

仓库直接入库 JavaCC 8.1.0 从 `src/main/jjtree/bsh.jjt` 生成的 Parser 相关源码，构建期不再重新生成，以免覆盖针对 Android 的手工调整；上游手写的 42 个 `BSH*.java` AST 节点实现保持原样。`Interpreter.VERSION` 由 `src/main/resources/bsh/version.properties` 提供，无需 Maven 资源过滤。

## 保留的 QFun 定制

- `bsh/classpath/BshLoaderManager`：Dex/外部 ClassLoader 注册与按文件 MD5 缓存的 `InMemoryDexClassLoader`。
- `bsh/classpath/BshScriptClassLoader`：脚本动态类 DEX 化与加载。
- `bsh/classpath/DexClassDefiner`、`bsh/util/DexClassLoaderHelper`、`bsh/util/DataUtil`：Dex 转换与文件校验工具。
- `ClassManagerImpl.defineClass` 与 `BshLambda` 根据运行期自动选择 DEX（Android `InMemoryDexClassLoader` / `ClassLoader.defineClass`）或原始字节码（JVM），同时保留上游的 `GeneratedClassSource` 注册、contextPublished 生命周期、Lambda 活引用捕获、嵌套 this 委派与并发缓存修复。
- `NameSpace.getClass` 中的 `BshLoaderManager.getClass(name)` Dex 查找钩子。
- `BshMethod(Method, Object)` 公共构造函数，供宿主以 Java 反射方法注册插件 API。
- `Interpreter.eval` 同步与 `NameSpace` 并发容器，用于 QFun 多协程回调共享单个 Interpreter 的场景；AST 节点自身缓存仍非完全线程安全，建议每个插件独立 Interpreter。

## 丢弃的旧 fork 定制

- 手写 `NumericLiterals.java` 与手写 `Parser` / `CharStream` 词法语法三件套，改用上游语义：下划线分隔、0b/0x/0 八进制与 O/S/I/L/W 后缀、最小负数 carve-out、按 Java 赋值规则检查范围（显式 cast 才回绕）、整数提升为 long/BigInteger（`0xffffffff` 求值为 `4294967295L` 而非 `-1`）。
- 桌面/服务端模块：`bsh/engine/*`、AWT/Swing Console、JSR-223 ScriptEngineFactory、桌面命令脚本与资源，以及依赖 AWT 的单元测试。
- 旧 README 中「动态注册 Activity」描述；fork 源码中不存在相关实现。

## 测试

`src/test/java` 保留与 Android library 兼容的数值语义、解析、命名空间、类路径缓存、并发与 SecurityGuard 回归子集；`src/test/java/bsh/NumericSemanticsTest.java` 已按上游数值语义重写。依赖 JSR-223、AWT/Console 或 JVM 原生 bytecode `defineClass` 的上游用例未纳入。

## 许可与来源

BeanShell 自 2.0b5 起以 [Apache License 2.0](LICENSE) 授权，归属与第三方声明见 [NOTICE](NOTICE)。本 fork 的上游源码来自 beanshell/beanshell，Android 定制与 Dex 加载适配来自 QFun 项目原有 BeanShell fork。
