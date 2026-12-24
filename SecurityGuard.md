# SecurityGuard

宿主可通过 `bsh.security.SecurityGuard` 限制脚本操作：实现需要的回调，返回 `true` 放行、`false` 拒绝，默认全部放行。任一已注册 guard 拒绝即拒绝。

```java
import bsh.Interpreter;
import bsh.security.SecurityGuard;
import java.util.List;

SecurityGuard guard = new SecurityGuard() {
    @Override
    public boolean canInvokeMethod(Object receiver, String name, Object[] args) {
        return !(receiver instanceof List && "size".equals(name));
    }
};

Interpreter.mainSecurityGuard.add(guard);
try {
    new Interpreter().eval("list = new java.util.ArrayList(); list.size();");
    // 抛 EvalError，消息含 SecurityError
} finally {
    Interpreter.mainSecurityGuard.remove(guard);
}
```

## 回调

| 回调 | 检查的操作 |
| --- | --- |
| `canConstruct(Class<?> type, Object[] args)` | 构造对象（含匿名实现） |
| `canInvokeMethod(Object receiver, String name, Object[] args)` | 实例方法调用（含 `super.method()`） |
| `canInvokeStaticMethod(Class<?> type, String name, Object[] args)` | 静态方法调用 |
| `canInvokeLocalMethod(String name, Object[] args)` | 本地方法/命令调用 |
| `canGetField(Object receiver, String name)` | 实例字段读取（含数组 `length`） |
| `canGetStaticField(Class<?> type, String name)` | 静态字段读取 |
| `canExtends(Class<?> superClass)` | 继承类（含匿名类体） |
| `canImplements(Class<?> interfaceType)` | 实现接口（含匿名接口体、Lambda 转换、脚本对象转接口） |

回调参数为解包后的值（数字为包装类型，空值为 `null`）。

## 注意事项

- `mainSecurityGuard` 是静态注册表，同一 `Interpreter` 类的所有实例共享；注册/注销非线程安全，不要在脚本执行期间修改；并发执行时 guard 需自行处理并发回调。
- 反射调用同样受检：`Method.invoke`、`Constructor.newInstance`/`Class.newInstance`、`Field.get`、`Array.getLength` 会触发对应的目标回调。
- 拒绝时抛 `bsh.security.SecurityError`，脚本求值中转为 `EvalError`。
- 脚本对象转 `Runnable`/`Serializable` 无法拦截。
- 无字段写入回调，无执行时间/内存限制；已放行的 Java 方法内部代码不受检。
