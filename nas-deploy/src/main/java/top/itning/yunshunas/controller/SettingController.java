package top.itning.yunshunas.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import top.itning.yunshunas.common.config.NasFtpProperties;
import top.itning.yunshunas.common.config.NasProperties;
import top.itning.yunshunas.common.db.ApplicationConfig;
import top.itning.yunshunas.common.model.RestModel;
import top.itning.yunshunas.music.config.ElasticsearchProperties;
import top.itning.yunshunas.music.config.NasMusicProperties;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import static top.itning.yunshunas.common.util.JsonUtils.OBJECT_MAPPER;

/**
 * @author itning
 * @since 2023/4/7 13:41
 */
@Validated
@RequestMapping("/api/setting")
@RestController
public class SettingController {

    /**
     * 敏感字段统一掩码，读取时不回传明文，提交时收到掩码则保留原值
     */
    private static final String MASK = "******";
    private static final Set<String> SENSITIVE_FIELDS = Set.of("password", "secretId", "secretKey");

    private final ApplicationConfig applicationConfig;

    @Autowired
    public SettingController(ApplicationConfig applicationConfig) {
        this.applicationConfig = applicationConfig;
    }

    @GetMapping("/{type}")
    public ResponseEntity<RestModel<Object>> getSetting(@PathVariable String type) {
        Object setting = switch (type) {
            case "nas" -> applicationConfig.getSetting(NasProperties.class);
            case "datasource" -> applicationConfig.getSetting(NasMusicProperties.class);
            case "ftp" -> applicationConfig.getSetting(NasFtpProperties.class);
            case "es" -> applicationConfig.getSetting(ElasticsearchProperties.class);
            default -> throw new IllegalArgumentException("未知类型");
        };
        return RestModel.ok(maskSecrets(OBJECT_MAPPER.valueToTree(setting)));
    }

    @PostMapping("/{type}")
    public ResponseEntity<RestModel<Object>> setSetting(@PathVariable String type, @RequestBody String value) throws Exception {
        return switch (type) {
            case "nas" -> saveSetting(value, NasProperties.class);
            case "datasource" -> saveSetting(value, NasMusicProperties.class);
            case "ftp" -> saveSetting(value, NasFtpProperties.class);
            case "es" -> saveSetting(value, ElasticsearchProperties.class);
            default -> throw new IllegalArgumentException("未知类型");
        };
    }

    private <T> ResponseEntity<RestModel<Object>> saveSetting(String value, Class<T> type) throws Exception {
        JsonNode incoming = OBJECT_MAPPER.readTree(value);
        JsonNode existing = OBJECT_MAPPER.valueToTree(applicationConfig.getSetting(type));
        JsonNode merged = restoreSecrets(incoming, existing);
        T property = OBJECT_MAPPER.treeToValue(merged, type);
        T saved = applicationConfig.setSetting(property);
        return RestModel.ok(maskSecrets(OBJECT_MAPPER.valueToTree(saved)));
    }

    private static JsonNode maskSecrets(JsonNode node) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode objectNode = (ObjectNode) node;
            Iterator<Map.Entry<String, JsonNode>> iterator = objectNode.fields();
            while (iterator.hasNext()) {
                Map.Entry<String, JsonNode> entry = iterator.next();
                JsonNode child = entry.getValue();
                if (SENSITIVE_FIELDS.contains(entry.getKey()) && child.isTextual() && !child.asText().isEmpty()) {
                    entry.setValue(OBJECT_MAPPER.getNodeFactory().textNode(MASK));
                } else {
                    maskSecrets(child);
                }
            }
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                maskSecrets(item);
            }
        }
        return node;
    }

    private static JsonNode restoreSecrets(JsonNode incoming, JsonNode existing) {
        if (incoming == null || incoming.isNull()) {
            return incoming;
        }
        if (incoming.isObject()) {
            ObjectNode result = OBJECT_MAPPER.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> iterator = incoming.fields();
            while (iterator.hasNext()) {
                Map.Entry<String, JsonNode> entry = iterator.next();
                String name = entry.getKey();
                JsonNode child = entry.getValue();
                JsonNode existingChild = existing != null && existing.isObject() ? existing.get(name) : null;
                if (SENSITIVE_FIELDS.contains(name) && child.isTextual() && MASK.equals(child.asText())) {
                    // 前端原样回传掩码：沿用已保存的原值；若不存在旧值则直接丢弃该字段，避免把掩码写成真实密码
                    if (existingChild != null && !existingChild.isNull()) {
                        result.set(name, existingChild.deepCopy());
                    }
                } else {
                    result.set(name, restoreSecrets(child, existingChild));
                }
            }
            return result;
        }
        if (incoming.isArray()) {
            ArrayNode result = OBJECT_MAPPER.createArrayNode();
            for (int i = 0; i < incoming.size(); i++) {
                JsonNode existingItem = existing != null && existing.isArray() && i < existing.size() ? existing.get(i) : null;
                result.add(restoreSecrets(incoming.get(i), existingItem));
            }
            return result;
        }
        return incoming;
    }
}
