package top.itning.yunshunas.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import top.itning.yunshunas.common.config.NasProperties;
import top.itning.yunshunas.common.db.ApplicationConfig;
import top.itning.yunshunas.common.model.RestModel;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SettingControllerTest {

    @Test
    void getSettingMasksSensitiveFields() {
        ApplicationConfig applicationConfig = mock(ApplicationConfig.class);
        NasProperties properties = new NasProperties();
        NasProperties.BasicAuthConfig basicAuth = new NasProperties.BasicAuthConfig();
        basicAuth.setUsername("itning");
        basicAuth.setPassword("plain-password");
        basicAuth.setIgnorePath(List.of("/webdav/**"));
        properties.setBasicAuth(basicAuth);
        when(applicationConfig.getSetting(NasProperties.class)).thenReturn(properties);

        SettingController controller = new SettingController(applicationConfig);
        ResponseEntity<RestModel<Object>> response = controller.getSetting("nas");

        JsonNode data = (JsonNode) response.getBody().getData();
        assertEquals("itning", data.get("basicAuth").get("username").asText());
        assertEquals("******", data.get("basicAuth").get("password").asText());
        // 不应修改缓存中的原对象
        assertEquals("plain-password", properties.getBasicAuth().getPassword());
    }

    @Test
    void setSettingKeepsOriginalPasswordWhenMaskIsSubmitted() throws Exception {
        ApplicationConfig applicationConfig = mock(ApplicationConfig.class);
        NasProperties existing = new NasProperties();
        NasProperties.BasicAuthConfig basicAuth = new NasProperties.BasicAuthConfig();
        basicAuth.setUsername("itning");
        basicAuth.setPassword("plain-password");
        existing.setBasicAuth(basicAuth);
        when(applicationConfig.getSetting(NasProperties.class)).thenReturn(existing);
        when(applicationConfig.setSetting(any(NasProperties.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SettingController controller = new SettingController(applicationConfig);
        String body = "{\"basicAuth\":{\"username\":\"itning\",\"password\":\"******\"},\"outDir\":\"D:/out\"}";
        ResponseEntity<RestModel<Object>> response = controller.setSetting("nas", body);

        ArgumentCaptor<NasProperties> captor = ArgumentCaptor.forClass(NasProperties.class);
        verify(applicationConfig).setSetting(captor.capture());
        // 保存的是原密码而不是掩码
        assertEquals("plain-password", captor.getValue().getBasicAuth().getPassword());
        assertEquals("D:/out", captor.getValue().getOutDir());

        JsonNode data = (JsonNode) response.getBody().getData();
        assertEquals("******", data.get("basicAuth").get("password").asText());
    }

    @Test
    void setSettingAcceptsNewPassword() throws Exception {
        ApplicationConfig applicationConfig = mock(ApplicationConfig.class);
        NasProperties existing = new NasProperties();
        NasProperties.BasicAuthConfig basicAuth = new NasProperties.BasicAuthConfig();
        basicAuth.setUsername("itning");
        basicAuth.setPassword("old-password");
        existing.setBasicAuth(basicAuth);
        when(applicationConfig.getSetting(NasProperties.class)).thenReturn(existing);
        when(applicationConfig.setSetting(any(NasProperties.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SettingController controller = new SettingController(applicationConfig);
        String body = "{\"basicAuth\":{\"username\":\"itning\",\"password\":\"new-password\"}}";
        ResponseEntity<RestModel<Object>> response = controller.setSetting("nas", body);

        ArgumentCaptor<NasProperties> captor = ArgumentCaptor.forClass(NasProperties.class);
        verify(applicationConfig).setSetting(captor.capture());
        assertEquals("new-password", captor.getValue().getBasicAuth().getPassword());

        JsonNode data = (JsonNode) response.getBody().getData();
        assertEquals("******", data.get("basicAuth").get("password").asText());
    }
}
