import com.squareup.javapoet.JavaFile;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

import java.io.File;
import java.nio.file.Files;

public abstract class AbstractJsonToPojoMojo extends AbstractMojo {

    // 扫描的源目录，默认在 /json 下
    @Parameter(property = "sourceDirectory", defaultValue = "${project.basedir}/json")
    protected File sourceDirectory;

    @Parameter(property = "target", required = true)
    protected TargetConfig target;

    // Maven 工程上下文
    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    protected MavenProject project;

    protected void executeGeneration(boolean generateDefaults) throws MojoExecutionException {
        if (target.packageName == null || target.packageName.trim().isEmpty()) {
            throw new MojoExecutionException("Configuration error: <packageName> is required inside <target>");
        }
        if (target.directory == null) {
            throw new MojoExecutionException("Configuration error: <directory> is required inside <target>");
        }


        GeneratorConfig config = GeneratorConfig.builder().generateDefaults(generateDefaults).build();
        JsonToJavaGenerator generator = new JsonToJavaGenerator(config);

        File[] jsonFiles = sourceDirectory.listFiles((dir, name) -> name.endsWith(".json"));
        if (jsonFiles == null || jsonFiles.length == 0) return;

        for (File file : jsonFiles) {
            try {
                String jsonContent = Files.readString(file.toPath());
                // 根据文件名生成类名: request.json -> Request
                String className = toPascalCase(file.getName().replace(".json", ""));

                // 调用你的生成器
                JavaFile javaFile = generator.generate(jsonContent, className, target.packageName);

                // 写入到目标文件夹 (JavaPoet 会自动处理 com/example/dto 等子目录)
                javaFile.writeTo(target.directory);

                getLog().info("Generated: " + target.directory.getAbsolutePath() + " -> " + className + ".java");
            } catch (Exception e) {
                throw new MojoExecutionException("Failed to process file: " + file.getName(), e);
            }
        }

        // 将生成的目录加入到 Maven 的编译路径中
        if (project != null) {
            project.addCompileSourceRoot(target.directory.getAbsolutePath());
        }
    }

    // 文件名转驼峰的辅助方法
    private String toPascalCase(String s) {
        String[] parts = s.split("_|-");
        StringBuilder camelCaseString = new StringBuilder();
        for (String part : parts) {
            if (part != null && part.trim().length() > 0) {
                camelCaseString.append(part.substring(0, 1).toUpperCase()).append(part.substring(1).toLowerCase());
            }
        }
        return camelCaseString.toString();
    }
}
