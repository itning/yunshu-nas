package top.itning.yunshunas.music.service.impl;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import top.itning.yunshunas.common.util.MultipartFileSender;
import top.itning.yunshunas.music.config.DataSourceConfig;
import top.itning.yunshunas.music.constant.MusicType;
import top.itning.yunshunas.music.datasource.DataSource;
import top.itning.yunshunas.music.datasource.LyricDataSource;
import top.itning.yunshunas.music.datasource.MusicDataSource;
import top.itning.yunshunas.music.dto.MusicMetaInfo;
import top.itning.yunshunas.music.entity.Music;
import top.itning.yunshunas.music.repository.MusicRepository;
import top.itning.yunshunas.music.service.FileService;
import top.itning.yunshunas.music.service.MusicMetaInfoService;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;

import static org.springframework.http.HttpHeaders.*;

/**
 * @author itning
 * @since 2020/9/5 12:30
 */
@Slf4j
@Service
public class FileServiceImpl implements FileService {
    private final MusicRepository musicRepository;
    private final MusicMetaInfoService musicMetaInfoService;

    private final Map<Class<? extends DataSource>, DataSourceConfig.DataSourceWrapper> readDataSourceMap;

    @Autowired
    public FileServiceImpl(MusicRepository musicRepository,
                           MusicMetaInfoService musicMetaInfoService,
                           Map<Class<? extends DataSource>, DataSourceConfig.DataSourceWrapper> readDataSourceMap) {
        this.musicRepository = musicRepository;
        this.musicMetaInfoService = musicMetaInfoService;
        this.readDataSourceMap = readDataSourceMap;
    }

    @Override
    public void getOneMusic(String id, HttpServletRequest request, HttpServletResponse response) throws Exception {
        String mediaType = musicRepository.findByMusicId(id)
                .flatMap(music -> MusicType.getMediaType(music.getType()))
                .orElse(MusicType.MP3.getMediaType());
        log.debug("Media Type: {}", mediaType);
        DataSourceConfig.DataSourceWrapper dataSourceWrapper = readDataSourceMap.get(MusicDataSource.class);
        MultipartFileSender.fromPath(resolveSafePath(dataSourceWrapper.config().getMusicFileDir(), id))
                .setContentType(mediaType)
                .with(request)
                .with(response)
                .no304CodeReturn()
                .serveResource();
    }

    @Override
    public void downloadMusic(String id, HttpServletRequest request, HttpServletResponse response) throws Exception {
        Music music = musicRepository.findByMusicId(id).orElse(null);
        if (null == music) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "音乐不存在");
            return;
        }
        MusicType musicType = MusicType.getMediaTypeEnum(music.getType()).orElse(MusicType.MP3);
        DataSourceConfig.DataSourceWrapper dataSourceWrapper = readDataSourceMap.get(MusicDataSource.class);
        Path path = resolveSafePath(dataSourceWrapper.config().getMusicFileDir(), id);
        File musicFile = path.toFile();
        if (!musicFile.isFile() || !musicFile.exists()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "音乐不存在");
            return;
        }
        response.setContentLengthLong(musicFile.length());
        response.setContentType(musicType.getMediaType());
        String fileName = String.format("%s - %s.%s", music.getName(), music.getSinger(), musicType.getExt());
        String encodedFileName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        String headerValue = String.format("attachment; filename=\"%s\"; filename*=UTF-8''%s", encodedFileName, encodedFileName);
        response.setHeader(CONTENT_DISPOSITION, headerValue);

        Files.copy(path, response.getOutputStream());
    }

    @Override
    public void getOneMusic(String musicName, String singer, MusicType type, HttpServletRequest request, HttpServletResponse response) throws Exception {
        Optional<Music> result = musicRepository.findByNameAndSingerAndType(musicName, singer, type.getType());
        if (result.isEmpty()) {
            response.setStatus(HttpStatus.NOT_FOUND.value());
            return;
        }
        Music music = result.get();
        String mediaType = MusicType.getMediaType(music.getType()).orElse(MusicType.MP3.getMediaType());
        DataSourceConfig.DataSourceWrapper dataSourceWrapper = readDataSourceMap.get(MusicDataSource.class);
        MultipartFileSender.fromPath(resolveSafePath(dataSourceWrapper.config().getMusicFileDir(), music.getMusicId()))
                .setContentType(mediaType)
                .with(request)
                .with(response)
                .no304CodeReturn()
                .serveResource();
    }

    @Override
    public String getLyric(String id) throws IOException {
        DataSourceConfig.DataSourceWrapper dataSourceWrapper = readDataSourceMap.get(LyricDataSource.class);
        File file = resolveSafePath(dataSourceWrapper.config().getLyricFileDir(), id).toFile();
        if (file.exists()) {
            return FileUtils.readFileToString(file, StandardCharsets.UTF_8);
        } else {
            return "";
        }
    }

    @Override
    public MusicMetaInfo getMusicMetaInfo(String id) {
        MusicType musicType = musicRepository.findByMusicId(id)
                .flatMap(music -> MusicType.getMediaTypeEnum(music.getType()))
                .orElse(MusicType.MP3);
        try {
            DataSourceConfig.DataSourceWrapper dataSourceWrapper = readDataSourceMap.get(MusicDataSource.class);
            return musicMetaInfoService.metaInfo(resolveSafePath(dataSourceWrapper.config().getMusicFileDir(), id).toFile(), musicType);
        } catch (Exception e) {
            log.error("获取音乐信息失败", e);
        }
        return null;
    }

    @Override
    public void getMusicCover(String id, String range, HttpServletRequest request, HttpServletResponse response) throws Exception {
        MusicMetaInfo metaInfo = this.getMusicMetaInfo(id);
        if (null == metaInfo || CollectionUtils.isEmpty(metaInfo.getCoverPictures())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        MusicMetaInfo.CoverPicture coverPicture = metaInfo.getCoverPictures().get(0);
        byte[] binaryData = coverPicture.getBinaryData();
        if (null == binaryData) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setHeader(CONTENT_TYPE, coverPicture.getMimeType() == null ? "image/png" : coverPicture.getMimeType());
        response.setIntHeader(CONTENT_LENGTH, binaryData.length);
        response.setStatus(HttpStatus.OK.value());
        try (ServletOutputStream output = response.getOutputStream()) {
            output.write(binaryData);
            output.flush();
        } catch (Exception e) {
            log.error("发送封面数据失败", e);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 将 id 安全地解析到 baseDir 内的文件：
     * 拒绝任何包含路径分隔符或 ".." 的 id，并在规范化后校验仍位于 baseDir 之内，防止路径穿越。
     */
    private static Path resolveSafePath(String baseDir, String id) {
        if (StringUtils.isBlank(baseDir)) {
            throw new IllegalArgumentException("文件目录未配置");
        }
        if (StringUtils.isBlank(id) || id.contains("/") || id.contains("\\") || id.contains("..") || id.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("非法的文件ID");
        }
        Path base = Paths.get(baseDir).toAbsolutePath().normalize();
        Path target = base.resolve(id).normalize();
        if (!target.startsWith(base)) {
            throw new IllegalArgumentException("非法的文件路径");
        }
        return target;
    }
}
