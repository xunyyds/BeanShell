# 脚本迁移：2.x → 3.x

从 BeanShell 2.x 脚本迁到 3.x 时的行为差异。引入坐标与环境要求见 README。

| 场景 | 2.x | 3.x | 迁移写法 |
| --- | --- | --- | --- |
| 类型声明装不下数值，如 `byte b = 300;`、`int x = 3.7;` | 静默截断/回绕 | 报错；整数值装得下则不论数值类型都接受 | 依赖旧截断时写显式强转，如 `(int) 3.7`、`(byte) 300` |
| 数组下标/长度为小数，如 `a[1.7]`、`new int[2.5]` | 截断为整数 | 报错 | 写 `a[(int) 1.7]` |
| 小数传给 `int` 形参的 Java 方法 | 方法未找到 | 找到方法后抛 `ClassCastException` | 两种情况都要先强转实参 |
| 重新赋值，如 `int i = 5; i = i / 2.0;` | 报错 | 结果为整数时接受，非整数报错 | 需要截断时显式强转 |
| 复合赋值需窄化，如 `int i = 5; i += 2.5;` | 报错 | 按 Java 隐式强转，结果 `7` | 无需改写；`++`/`--` 窄化行为与 2.x 相同 |
| 赋值转换失败，如 `int i = 1; i = "x";` | 脚本终止，`catch` 抓不到 | 抛可捕获的 `ClassCastException`（声明、重赋值、数组元素、字段、实参、返回值均然） | 可用 `try/catch (ClassCastException e)` 处理 |
| 数值装不下存入数值数组，如 `bytes[0] = 300` | 抛 `ArrayStoreException` | 抛 `ClassCastException`；类型不对（如字符串存入 `int[]`）仍抛 `ArrayStoreException` | 按异常类型区分处理 |
| 块内新建无类型变量，如 `{ x = 5; }` 后读 `x` | 早期版本外层可见 | 变量属于块内，外层读到 `void` | 在需要使用的作用域先初始化（如 `x = null;`），块内赋值即更新它 |
| 未定义值参与表达式，如 `"hello " + missing` | 拼成文本 `void` | 求值报错 | 先初始化或用 `missing == void` 检查存在性；`null` 与未定义不同，不要互换检查 |
| 循环内创建匿名类/脚本对象/Lambda 捕获循环变量 | 全部看到最后一轮的值 | 每轮独立作用域，各看本轮值 | 依赖旧行为读最终值时，改存循环外变量 |
| `print()` 输出非字符串/字符，如 `print(5);` | 只输出值 `5` | 附带类型，如 `5I :int` | 输出需被程序解析时用 `print("" + x)`，或 `System.out.println(x)`（后者绕过 `Interpreter.setOut()`/`setOutputFile()`） |
| 数组越界写入，如 `arr[10] = 5`（含 `arr[i] += x`、`arr[i]++` 的先读） | 抛 `catch` 抓不到的 `EvalError` | 抛可捕获的 `ArrayIndexOutOfBoundsException` | 可直接捕获；原有先查边界的写法仍可用 |
| `list[i]` 下标语法 | 不支持 | 支持，越界写入抛 `IndexOutOfBoundsException` | — |
| 基本类型值的包装暴露，如 `int i = 1; i.getClass()` | `bsh.Primitive.class`，且有 `i.getValue()` | `int.class`，`getValue()` 方法未找到；`getType()` 仍可用 | 直接用 `i`；判基本类型用 `i.getClass().isPrimitive()` |
| 数值判型/取 `Number` | `i instanceof Number` 为假，不能赋给 `Number` | `instanceof Number` 可替代 `isNumber()`，`Number n = i;` 可替代 `numberValue()`；`char` 不是 `Number` | 按 3.x 写法改 |
| `null` 传给 Java 可变参数，如 `f((Object) null)`（`f` 为 `Object...`） | 传 null 数组 | 按声明类型区分：`(Object) null` 是一元素数组 `[null]`，裸 `null`/`(Object[]) null` 是 null 数组，无实参是空数组（2.x 报错） | 要一元素 null 写 `(Object) null` 或 `new Object[] {null}` |
| 类型化变量/强转/字段/数组元素/方法结果的 `null` 参与重载选择 | 一律按 null 数组 | 保留声明类型，如 `Object e = null; pick(e)` 选 `pick(Object)` 而非 `pick(Object...)`；构造器同理 | 靠强转明确目标重载 |
| 非 null 实参的重载分发 | 按运行时类型 | 不变，仍按运行时类型；裸 `null` 歧义时优先 `String`；无声明类型的 null 保持无类型行为 | 脚本自定义可变参数打包、生成构造器委派不在此列 |
| `Object[]` 传给类型化可变参数，如 `getDeclaredMethod("run", types)` | 方法未找到 | 逐元素转换后调用；展开实参 `f(a, b, c)` 也可调用（2.x 不能） | 无需预先构造类型正确的数组 |
| 调用不存在的方法名但有同名 JavaBean 访问器，如只有 `isUp()` 时调 `getter.up()` | 方法未找到 | 回退到属性访问器，返回 `true` | 真实方法优先（哪怕访问器参数更具体）；真实方法抛异常不触发回退；要调 setter 直接写 `setTitle("x")` |
| Lambda 表达式 | 不支持 | 新增 `x -> ...`、`(a, b) -> ...`、`(Type a) -> ...`，可直接作函数式接口值、无需强转 | 新语法，不影响旧脚本解析 |
| Lambda 块体返回数组，如 `x -> {1,2,3}` | — | `{...}` 按语句块解析而报错 | 加括号：`x -> ({1,2,3})` |
| Lambda 捕获变量 | — | 按引用捕获：外部改动可见，Lambda 内也可改写捕获变量 | 需要快照时先复制到新变量 |
| Lambda 返回值装不下接口返回类型，如比较器 `(a, b) -> a - b` 比较小数 | — | 报错，同数值赋值规则 | 用 `Double.compare(a, b)` 或强转 `(int) (a - b)` |
| Lambda 实参匹配多个重载 | — | 按结果/形态选：有结果选 `Supplier` 而非 `Runnable`；`m(Callable)` 与 `m(Supplier)` 并存时 `m(() -> 1)` 选 `Callable` | 显式强转选重载，如 `m((java.util.function.Supplier) () -> 1)` |
| `switch` 的值为 `null` | 走 `default` | 有 `case null` 走它，否则抛 `NullPointerException` | 需要旧行为时补 `case null` |
| Java 类静态初始化时机 | 声明该类型变量（如 `Boom b = null;`）即触发 | 首次真正使用时才触发，同 Java | 依赖声明触发副作用的脚本改为显式使用该类 |
| Java getter/setter 抛异常，如读 `bean.name` | 抛 `catch` 抓不到的属性访问错误 | 原异常透传，可 `catch` 具体异常类型 | 按具体异常捕获 |
| 读不存在的 Map 键，如 `m{"key"}` | 返回 `null` | 返回 `void` | 用 `== void` 判断键不存在 |
| 内置 HTTP 服务/远程控制台：`server()` 命令、`bsh.util.Httpd`、`bsh.util.Sessiond`、`bsh.servlet` 包、远程控制台 applet | 可用 | 已移除，调用报命令未找到 | 改用宿主应用自己的服务实现 |
| 嵌入时解析错误信息文本 | `EvalError`/`TargetError` 的 `getMessage()` 为旧格式 | 消息格式已变，不要解析文本 | 改用 `getErrorLineNumber()`、`getErrorSourceFile()`、`getErrorText()`、`getCause()` |
| 嵌入的坐标与运行环境 | 上游旧坐标 | 以本仓库 README 的坐标为准，环境要求以 `build.gradle.kts` 为准 | 不要照抄上游文档的坐标与 Java 版本说明 |

迁移后用代表性脚本在目标版本上实测一遍，尤其是靠结果选重载、值跨 Java/脚本边界的场景。
