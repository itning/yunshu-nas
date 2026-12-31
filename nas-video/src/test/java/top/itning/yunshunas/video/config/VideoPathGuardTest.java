package top.itning.yunshunas.video.config;

import org.junit.jupiter.api.Test;
import top.itning.yunshunas.common.config.NasProperties;
import top.itning.yunshunas.common.db.ApplicationConfig;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VideoPathGuardTest {

    @Test
    void allowsPathsInsideConfiguredRootsOnly() {
        ApplicationConfig applicationConfig = mock(ApplicationConfig.class);
        NasProperties properties = new NasProperties();
        String root = new File(System.getProperty("java.io.tmpdir"), "video-root").getAbsolutePath();
        properties.setVideoRootDirs(List.of(root));
        when(applicationConfig.getSetting(NasProperties.class)).thenReturn(properties);

        VideoPathGuard guard = new VideoPathGuard(applicationConfig);

        assertTrue(guard.isRestricted());
        assertTrue(guard.isAllowed(new File(root, "a.mp4")));
        assertTrue(guard.isAllowed(new File(root, "sub/dir/b.mp4")));
        assertFalse(guard.isAllowed(new File(System.getProperty("java.io.tmpdir"), "outside.mp4")));
        assertFalse(guard.isAllowed(new File(root, "../outside.mp4")));
        assertDoesNotThrow(() -> guard.requireAllowed(new File(root, "a.mp4")));
        assertThrows(IllegalArgumentException.class, () -> guard.requireAllowed(new File(root, "../outside.mp4")));
    }

    @Test
    void keepsBackwardCompatibleBehaviorWhenNotConfigured() {
        ApplicationConfig applicationConfig = mock(ApplicationConfig.class);
        when(applicationConfig.getSetting(NasProperties.class)).thenReturn(new NasProperties());

        VideoPathGuard guard = new VideoPathGuard(applicationConfig);

        assertFalse(guard.isRestricted());
        assertTrue(guard.isAllowed(new File(System.getProperty("java.io.tmpdir"), "any.mp4")));
    }
}
