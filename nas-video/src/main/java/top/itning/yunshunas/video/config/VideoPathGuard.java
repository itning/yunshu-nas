package top.itning.yunshunas.video.config;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import top.itning.yunshunas.common.config.NasProperties;
import top.itning.yunshunas.common.db.ApplicationConfig;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

/**
 * 视频目录访问白名单。
 * <p>当 NasProperties.videoRootDirs 配置了内容时，视频文件浏览与删除只允许在配置的根目录内进行；
 * 未配置时保持旧行为以兼容已有部署。</p>
 *
 * @author itning
 */
@Component
public class VideoPathGuard {

    private final ApplicationConfig applicationConfig;

    public VideoPathGuard(ApplicationConfig applicationConfig) {
        this.applicationConfig = applicationConfig;
    }

    /**
     * 读取已配置的视频根目录（规范化后的绝对路径）
     */
    public List<File> configuredRoots() {
        NasProperties nasProperties = applicationConfig.getSetting(NasProperties.class);
        if (nasProperties == null || CollectionUtils.isEmpty(nasProperties.getVideoRootDirs())) {
            return List.of();
        }
        return nasProperties.getVideoRootDirs().stream()
                .filter(StringUtils::isNotBlank)
                .map(dir -> new File(dir).toPath().toAbsolutePath().normalize().toFile())
                .toList();
    }

    public boolean isRestricted() {
        return !configuredRoots().isEmpty();
    }

    /**
     * 判断路径是否被允许访问
     */
    public boolean isAllowed(File file) {
        List<File> roots = configuredRoots();
        if (roots.isEmpty()) {
            return true;
        }
        Path target = file.toPath().toAbsolutePath().normalize();
        return roots.stream().anyMatch(root -> target.startsWith(root.toPath()));
    }

    /**
     * 路径不被允许时抛出异常
     */
    public void requireAllowed(File file) {
        if (!isAllowed(file)) {
            throw new IllegalArgumentException("路径不在允许的视频目录范围内: " + file.getPath());
        }
    }
}
