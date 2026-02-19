# JTJG CodeGen Maven Plugin

一个强大的轻量级 Maven 插件，专为处理复杂 JSON 结构（如 AIGC 平台的嵌套载荷、异构数组等）而设计。它可以根据 JSON 模板文件，自动生成带有 Lombok 注解的健壮 Java POJO 类。

### 版本
 JDK 21

##  核心特性

* **双模式生成**：
    * **Request 模式**：基于 JSON 值自动生成字段的默认值，极大简化复杂请求体的构造过程。
    * **Response 模式**：生成纯净的 DTO 对象，用于安全地接收 API 响应。
* **智能列表推断 (Smart List Inference)**：
    * 遇到对象数组时（如 `[{"id": 1}, {"id": 2, "name": "A"}]`），自动提取所有对象的**并集字段**生成内部类。
    * 遇到异构数组时（如 ComfyUI 的 `["14", 0]`），智能降级为安全的 `List<Object>`。
* **安全标识符处理**：完美解决 JSON Key 为纯数字（如 `"10"`）或包含非法字符的情况，自动转换为合法的 Java 变量名（如 `_10`）。
* **Lombok 全面集成**：自动为类加上 `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`, `@Accessors(chain = true)`，省去大量样板代码。

##  快速开始

### 1. 引入插件

在你的业务项目（如 Spring Boot 工程）的 `pom.xml` 中引入本插件：

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.jtjg</groupId>
            <artifactId>jtjg-codegen-maven</artifactId>
            <version>1.0-SNAPSHOT</version>
            <configuration>
                <target>
                    <packageName>org.example.yourproject.pojo</packageName>
                    <directory>src/main/java</directory>
                </target>
                
                </configuration>
        </plugin>
    </plugins>
</build>
```
### 2. 准备JSON模版
在项目根目录下创建一个 json 文件夹（或你通过 <sourceDirectory> 指定的文件夹），并将你的 API JSON 模板放入其中。
文件名将自动被转换为 帕斯卡命名（PascalCase）的 Java 类名。

例如，创建文件 json/create_order_req.json:
```
{
  "user_id": 1001,
  "items": [
    { "item_id": "A1", "qty": 2 }
  ]
}
```
### 3. 执行生成命令
在 IDEA 右侧的 Maven 面板中，找到 jtjg 插件目录，双击以下指令之一；或者在终端中运行：

|  生成带默认值的 Request 对象：
````
mvn jtjg:generate-request
````
|  生成无默认值的 Response DTO 对象:
````
mvn jtjg:generate-response
````
执行成功后，对应的 Java 文件将直接出现在你的 ** src/main/java/org/example/yourproject/pojo ** 目录下。

#### ⚠️注意事项

如果 <directory> 指定为项目源码目录（如 src/main/java），每次运行插件都会覆盖原有的同名文件。请勿在生成的类中手动添加自定义业务逻辑代码。

插件运行前会进行强校验（Fail-Fast），如果找不到指定的 JSON 目录或未配置 <target>，构建将立刻中断并报错提示。

