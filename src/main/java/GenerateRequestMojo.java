import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;


@Mojo(name = "generate-request", defaultPhase = LifecyclePhase.GENERATE_SOURCES)
public class GenerateRequestMojo extends AbstractJsonToPojoMojo {
    @Override
    public void execute() throws MojoExecutionException {
        getLog().info("Starting generation with default values (Request Mode)...");
        executeGeneration(true); // true = 带默认值
    }
}
