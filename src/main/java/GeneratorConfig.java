import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
public class GeneratorConfig {
    /**
     * 是否根据 JSON 值生成字段的默认值
     * true: 生成 private String model = "v1.5";
     * false: 生成 private String model;
     */
    @Builder.Default
    private boolean generateDefaults = false;

    /**
     * 是否使用 Lombok 注解 (预留扩展)
     */
    @Builder.Default
    private boolean useLombok = true;

}
