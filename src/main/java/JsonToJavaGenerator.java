import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.squareup.javapoet.*;

import javax.lang.model.element.Modifier;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class JsonToJavaGenerator {
    public static final ObjectMapper objectMapper = new ObjectMapper();
    private final GeneratorConfig config;
    public JsonToJavaGenerator(GeneratorConfig config) {
        this.config = config;
    }
    /**
     *
     * @param jsonStr Json文本
     * @param className 类名称
     * @param packageName 包名 (如: com.example.dto)
     * @return 完整的 Java 代码字符串
     */
    public JavaFile generate(String jsonStr, String className, String packageName) throws IOException {
        JsonNode rootNode = objectMapper.readTree(jsonStr);
        // 构造类型定义函数
        TypeSpec typeSpec = buildTypeSpec(className, rootNode, false);
        // 生成java文件
        return JavaFile.builder(packageName, typeSpec)
                .indent("    ")
                .build();
    }

    /**
     *  递归构建类定义(TypeSpec)
     */
    private TypeSpec buildTypeSpec(String className, JsonNode node, boolean isStaticAllowed) throws IOException {
        // 构造类构建器
        TypeSpec.Builder classBuilder = TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PUBLIC);
        // 构造 @Accessors(chain = true) 注解
        AnnotationSpec accessorsAnnotation = AnnotationSpec.builder(ClassName.get("lombok.experimental", "Accessors"))
                .addMember("chain", "$L", true)
                .build();

        // 添加 Lombok 注解: @Data, @Builder, @NoArgsConstructor, @AllArgsConstructor
        classBuilder.addAnnotation(ClassName.get("lombok", "Data"));
        classBuilder.addAnnotation(ClassName.get("lombok", "Builder"));
        classBuilder.addAnnotation(ClassName.get("lombok", "NoArgsConstructor"));
        classBuilder.addAnnotation(ClassName.get("lombok", "AllArgsConstructor"));
        classBuilder.addAnnotation(accessorsAnnotation);
        // 内部类加上static
        if (isStaticAllowed) {
            classBuilder.addModifiers(Modifier.STATIC);
        }
        if (!node.isObject()) {
            throw new IllegalArgumentException("JSON root must be an object");
        }
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String fieldName = field.getKey();
            JsonNode fieldValue = field.getValue();
            // 生成类中字段
            FieldSpec fieldSpec = buildFieldSpec(fieldName, fieldValue, classBuilder);
            classBuilder.addField(fieldSpec);
        }
        return classBuilder.build();
    }

    private FieldSpec buildFieldSpec(String fieldName, JsonNode fieldValue, TypeSpec.Builder parentClassBuilder) throws IOException {
        String camelName = toCamelCase(fieldName);
        TypeName typeName ;
        String content = null;
        // 类型判断逻辑
        if (fieldValue.isTextual()) {
            typeName = TypeName.get(String.class);
        } else if (fieldValue.isBoolean()) {
            typeName = TypeName.get(Boolean.class);
        } else if (fieldValue.isInt()) {
            typeName = TypeName.get(Integer.class);
        } else if (fieldValue.isDouble() || fieldValue.isFloat()) {
            typeName = TypeName.get(Double.class);
        } else if (fieldValue.isLong()) {
            typeName = TypeName.get(Long.class);
        } else if (fieldValue.isArray()) {
            typeName = determineListType(fieldName, fieldValue, parentClassBuilder);
        } else if (fieldValue.isObject()) {
            // 处理嵌套对象
            // 1. 根据字段名生成内部类类名 (如: "user_info" -> "UserInfo")
            String innerClassName = toPascalCase(fieldName);

            // 2. 递归调用 buildTypeSpec 生成内部类
            TypeSpec innerClass = buildTypeSpec(innerClassName, fieldValue, true);

            // 3. 将内部类添加到父类中
            parentClassBuilder.addType(innerClass);

            // 4. 字段类型就是这个内部类
            typeName = ClassName.get("", innerClassName);
        } else if (fieldValue.isNull()){
            typeName = TypeName.get(Object.class);
            content = "TODO: Type inferred as Object due to null value in JSON source";
        } else {
            typeName = TypeName.get(Object.class);
        }
        FieldSpec.Builder fieldBuilder = FieldSpec.builder(typeName, camelName, Modifier.PRIVATE)
                // 添加形如 @JsonProperty("user_info") 的注解
                .addAnnotation(AnnotationSpec.builder(ClassName.get(JsonProperty.class))
                        .addMember("value", "$S", fieldName)
                        .build());
        if (content != null) {
            fieldBuilder.addJavadoc(content);
        }
        if (config.isGenerateDefaults()) {
            applyDefaultValue(fieldBuilder, fieldValue);
        }
        return fieldBuilder.build();
    }

    /**
     *  处理 列表 类型
     */
    private TypeName determineListType(String fieldName, JsonNode arrayNode, TypeSpec.Builder parentClassBuilder) throws IOException {
        // 1. 空数组兜底  List<Object>
        if (arrayNode.isEmpty()) {
            return ParameterizedTypeName.get(ClassName.get(List.class), ClassName.get(Object.class));
        }

        // 2. 扫描全数组，确定类型特征
        boolean allObjects = true;
        boolean allStrings = true;
        boolean allIntegers = true; // 包含 Long
        boolean allDoubles = true;  // 包含 Float
        boolean allBooleans = true;

        for (JsonNode element : arrayNode) {
            if (!element.isObject()) allObjects = false;
            if (!element.isTextual()) allStrings = false;
            if (!element.isIntegralNumber()) allIntegers = false;
            if (!element.isFloatingPointNumber()) allDoubles = false;
            if (!element.isBoolean()) allBooleans = false;
        }

        // 3. 判别数组内元素类型
        TypeName elementType;

        if (allObjects) {
            // --- 场景 A: 对象列表 ---

            // 3.1: 生成合适的类名 (Item)
            String innerClassName = toPascalCase(fieldName);
            if (innerClassName.endsWith("s")) {
                innerClassName = innerClassName.substring(0, innerClassName.length() - 1);
            } else {
                innerClassName += "Item";
            }
            // 3.2: 合并所有对象的字段
            // 处理形如 [{"id":1}, {"id":2, "note":"vip"}] 的情况
            JsonNode mergedSchema = mergeAllObjectsInArray(arrayNode);

            // 3.3: 生成内部类
            // isInnerClass = true (允许 static)
            TypeSpec innerClass = buildTypeSpec(innerClassName, mergedSchema, true);

            // 添加到父类
            parentClassBuilder.addType(innerClass);

            // 返回 List<Item>
            elementType = ClassName.bestGuess(innerClassName);

        } else if (allStrings) {
            // 纯字符串列表
            elementType = ClassName.get(String.class);
        } else if (allIntegers) {
            // 纯数字列表
            elementType = ClassName.get(Integer.class);
        } else if (allDoubles) {
            elementType = ClassName.get(Double.class);
        } else if (allBooleans) {
            elementType = ClassName.get(Boolean.class);
        } else {
            // 混合类型 形如 ["v1", 0]
            elementType = ClassName.get(Object.class);
        }

        return ParameterizedTypeName.get(ClassName.get(List.class), elementType);
    }
    /**
     * 辅助方法：合并数组中所有对象的字段 (并集)
     */
    private JsonNode mergeAllObjectsInArray(JsonNode arrayNode) {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode mergedNode = mapper.createObjectNode();

        for (JsonNode element : arrayNode) {
            if (element.isObject()) {
                Iterator<Map.Entry<String, JsonNode>> fields = element.fields();
                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> field = fields.next();
                    String key = field.getKey();
                    JsonNode value = field.getValue();

                    // 核心合并策略：
                    // 1. 如果 mergedNode 没有这个 key，加进去。
                    // 2. 如果 mergedNode 已经有这个 key，但由于之前的元素该字段是 null，导致类型推断是 Object，
                    //    而当前 value 不是 null，则覆盖它（为了获取更准确的类型信息）。
                    if (!mergedNode.has(key) || (mergedNode.get(key).isNull() && !value.isNull())) {
                        mergedNode.set(key, value);
                    }
                }
            }
        }
        return mergedNode;
    }

    /**
     * 生成默认值逻辑
     */
    private void applyDefaultValue(FieldSpec.Builder fieldSpecBuilder, JsonNode node) {
        // null 和 对象类型通常不生成默认值
        if (node.isNull() || node.isObject()) return;

        // 1. 处理数组 (支持 ComfyUI 的混合 List)
        if (node.isArray()) {
            // 如果是空数组，或者是纯对象数组(items)，通常不生成默认值以免代码冗余
            // 这里我们简单判定：只要数组里有非 Object 的东西（比如字符串、数字），就生成默认值
            // 或者是 ComfyUI 那种 ["14", 0]
            if (node.size() > 0 && !node.get(0).isObject()) {
                CodeBlock.Builder initBlock = CodeBlock.builder();
                initBlock.add("$T.of(", java.util.List.class);

                for (int i = 0; i < node.size(); i++) {
                    JsonNode element = node.get(i);
                    if (i > 0) initBlock.add(", ");

                    if (element.isTextual()) initBlock.add("$S", element.asText());
                    else if (element.isIntegralNumber()) initBlock.add("$L", element.asLong());
                    else if (element.isFloatingPointNumber()) initBlock.add("$L", element.asDouble());
                    else if (element.isBoolean()) initBlock.add("$L", element.asBoolean());
                    else initBlock.add("null");
                }
                initBlock.add(")");

                // 必须加 @Builder.Default 否则 Builder 模式会忽略
                fieldSpecBuilder.addAnnotation(ClassName.get("lombok", "Builder", "Default"));
                fieldSpecBuilder.initializer(initBlock.build());
            }
            return;
        }

        // 2. 处理基本类型
        fieldSpecBuilder.addAnnotation(ClassName.get("lombok", "Builder", "Default"));

        if (node.isTextual()) {
            fieldSpecBuilder.initializer("$S", node.asText());
        } else if (node.isBoolean()) {
            fieldSpecBuilder.initializer("$L", node.asBoolean());
        } else if (node.isInt() || node.isLong()) {
            fieldSpecBuilder.initializer("$L", node.asLong());
        } else if (node.isDouble()) {
            fieldSpecBuilder.initializer("$L", node.asDouble());
        }
    }

    // --- 工具方法：字符串处理 ---

    // 下划线转驼峰 (user_name -> userName)
    private String toCamelCase(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }

        StringBuilder sb = new StringBuilder();
        boolean nextUpper = false;

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            // 处理分隔符 (下划线、空格、减号、点号)
            if (c == '_' || c == ' ' || c == '-' || c == '.') {
                if (sb.length() > 0) { // 只有不在开头时才触发大写，避免 _name 变成 Name
                    nextUpper = true;
                }
            } else {
                if (nextUpper) {
                    sb.append(Character.toUpperCase(c));
                    nextUpper = false;
                } else {
                    // 保持原样
                    sb.append(c);
                }
            }
        }

        String result = sb.toString();

        // 如果结果为空或者以数字开头，添加下划线前缀
        if (result.isEmpty()) {
            return "_empty"; // 兜底空 key
        }
        if (Character.isDigit(result.charAt(0))) {
            return "_" + result;
        }

        // 处理 Java 关键字 (如 private, class, int 等)
        if (isJavaKeyword(result)) {
            return "_" + result;
        }

        return result;
    }
    /**
     * 将 JSON key 转换为合法的 Java 类名 (帕斯卡命名)
     * 1. 10 -> _10 (类名也不能以数字开头)
     * 2. user_name -> UserName
     */
    private String toPascalCase(String s) {
        String camel = toCamelCase(s);
        // 这里的 camel 已经是经过处理的 (比如 _10 或 userName)
        if (camel.isEmpty()) return "_Empty";

        // 将第一个字符大写
        return Character.toUpperCase(camel.charAt(0)) + camel.substring(1);
    }

    /**
     * 简单的 Java 关键字检查 (按需添加)
     */
    private boolean isJavaKeyword(String s) {
        return s.equals("public") || s.equals("private") || s.equals("protected") ||
                s.equals("class") || s.equals("interface") || s.equals("enum") ||
                s.equals("static") || s.equals("final") || s.equals("void") ||
                s.equals("int") || s.equals("long") || s.equals("boolean") ||
                s.equals("double") || s.equals("float") || s.equals("package") ||
                s.equals("import") || s.equals("return") || s.equals("try") ||
                s.equals("catch") || s.equals("default") || s.equals("new") ||
                s.equals("data") || s.equals("builder") || s.equals("Accessors") ||
                s.equals("string") ;
    }
}
