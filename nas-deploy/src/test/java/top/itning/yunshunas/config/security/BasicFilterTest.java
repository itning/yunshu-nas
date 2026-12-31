package top.itning.yunshunas.config.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.itning.yunshunas.common.config.NasProperties;
import top.itning.yunshunas.common.db.ApplicationConfig;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BasicFilterTest {

    private ApplicationConfig applicationConfig;
    private BasicFilter basicFilter;
    private Logger filterLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        applicationConfig = mock(ApplicationConfig.class);
        NasProperties properties = new NasProperties();
        NasProperties.BasicAuthConfig basicAuth = new NasProperties.BasicAuthConfig();
        basicAuth.setUsername("itning");
        basicAuth.setPassword("pass:with:colon");
        properties.setBasicAuth(basicAuth);
        when(applicationConfig.getSetting(NasProperties.class)).thenReturn(properties);
        basicFilter = new BasicFilter(applicationConfig);

        filterLogger = (Logger) LoggerFactory.getLogger(BasicFilter.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        filterLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        filterLogger.detachAppender(logAppender);
    }

    @Test
    void acceptsPasswordContainingColon() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/video/abc");
        request.addHeader("Authorization", basic("itning", "pass:with:colon"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        basicFilter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertEquals(200, response.getStatus());
    }

    @Test
    void rejectsWrongPasswordWithoutLoggingIt() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/video/abc");
        request.addHeader("Authorization", basic("itning", "super-secret-wrong-password"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        basicFilter.doFilter(request, response, chain);

        assertNull(chain.getRequest());
        assertEquals(401, response.getStatus());
        assertFalse(logAppender.list.stream().anyMatch(e -> e.getFormattedMessage().contains("super-secret-wrong-password")));
    }

    private static String basic(String username, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }
}
