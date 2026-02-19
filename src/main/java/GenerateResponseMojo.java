import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;

@Mojo(name = "generate-response", defaultPhase = LifecyclePhase.GENERATE_SOURCES)
public class GenerateResponseMojo extends AbstractJsonToPojoMojo {
    @Override
    public void execute() throws MojoExecutionException {
        getLog().info("Starting generation without default values (Response Mode)...");
        executeGeneration(false); // false = 无默认值
    }
}
