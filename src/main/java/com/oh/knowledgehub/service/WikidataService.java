package com.oh.knowledgehub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * Wikidata 外部知识增强服务
 *
 * <p>三步：
 * 1. 从文档内容提取技术短语（LLM）
 * 2. 在 Wikidata 搜索匹配实体 QID
 * 3. 拉取关联实体和属性
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WikidataService {

    // 本机网络 IPv4 线路被墙、IPv6 畅通，必须在任何 DNS 解析/连接前强制偏好 IPv6。
    // 放在 static 块：类加载最早阶段执行，早于所有网络请求。
    static {
        System.setProperty("java.net.preferIPv6Addresses", "true");
    }

    private final ObjectMapper objectMapper;

    private RestTemplate restTemplate;

    private static final String SEARCH_API = "https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&language=zh&limit=5&search=";
    private static final String ENTITY_API = "https://www.wikidata.org/wiki/Special:EntityData/%s.json";

    // 关注的属性：P31(实例类型)、P527(组成部分)、P361(属于)、P279(子类)、P366(用途)、P921(主题)
    private static final Set<String> INTERESTED_PROPS = Set.of("P31", "P527", "P361", "P279", "P366", "P921");

    @PostConstruct
    void init() {
        // 直连（本机无代理，wikidata 直连可达）。
        // 关键：wikidata API 拒绝无 User-Agent 的请求（返回 403 或挂起），必须设置。
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(java.time.Duration.ofSeconds(10));
        factory.setReadTimeout(java.time.Duration.ofSeconds(15));
        this.restTemplate = new RestTemplate();
        this.restTemplate.setRequestFactory(factory);
        this.restTemplate.getInterceptors().add((request, body, execution) -> {
            request.getHeaders().set("User-Agent",
                    "oh-knowledge-hub/1.0 (personal knowledge hub; contact: localhost)");
            return execution.execute(request, body);
        });
        log.info("WikidataService direct connect (User-Agent set)");
    }

    /**
     * 根据关键词搜索 Wikidata 实体
     */
    public List<WikidataEntity> searchEntities(String keyword) {
        try {
            String url = SEARCH_API + java.net.URLEncoder.encode(keyword, "UTF-8");
            String json = restTemplate.getForObject(url, String.class);
            JsonNode root = objectMapper.readTree(json);
            List<WikidataEntity> results = new ArrayList<>();

            JsonNode search = root.path("search");
            for (JsonNode item : search) {
                results.add(new WikidataEntity(
                        item.path("id").asText(),
                        item.path("label").asText(),
                        item.path("description").asText(null),
                        item.path("url").asText(null)
                ));
            }
            return results;
        } catch (Exception e) {
            log.warn("Wikidata search failed for '{}': {}", keyword, e.getMessage());
            return List.of();
        }
    }

    /**
     * 获取实体的关联知识
     */
    public Map<String, Object> getEntityRelations(String qid) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            String url = String.format(ENTITY_API, qid);
            String json = restTemplate.getForObject(url, String.class);
            JsonNode root = objectMapper.readTree(json);

            JsonNode entity = root.path("entities").path(qid);
            result.put("qid", qid);
            result.put("label", entity.path("labels").path("zh-cn").path("value").asText(                     
                    entity.path("labels").path("zh").path("value").asText(
                            entity.path("labels").path("en").path("value").asText(qid))));
            result.put("description", entity.path("descriptions").path("zh-cn").path("value").asText(
                    entity.path("descriptions").path("zh").path("value").asText("")));

            // 解析 claims → 关联实体
            JsonNode claims = entity.path("claims");
            Map<String, List<Map<String, String>>> relations = new LinkedHashMap<>();

            for (var it = claims.fieldNames(); it.hasNext(); ) {
                String propId = it.next();
                if (!INTERESTED_PROPS.contains(propId)) continue;

                JsonNode propClaims = claims.path(propId);
                String propLabel = getPropertyLabel(root, entity, qid, propId);
                List<Map<String, String>> values = new ArrayList<>();

                for (JsonNode claim : propClaims) {
                    JsonNode mainsnak = claim.path("mainsnak");
                    if (!"value".equals(mainsnak.path("snaktype").asText())) continue;

                    JsonNode datavalue = mainsnak.path("datavalue").path("value");
                    String targetId = datavalue.path("id").asText(null);
                    if (targetId == null) continue;

                    String targetLabel = entity.path("labels").path("en").path("value").asText(targetId);

                    Map<String, String> v = new LinkedHashMap<>();
                    v.put("qid", targetId);
                    v.put("label", targetLabel);
                    values.add(v);
                }
                if (!values.isEmpty()) {
                    relations.put(cleanPropLabel(propLabel), values);
                }
            }

            result.put("relations", relations);
        } catch (Exception e) {
            log.warn("Wikidata entity query failed for {}: {}", qid, e.getMessage());
            result.put("error", e.getMessage());
        }
        return result;
    }

    private String getPropertyLabel(JsonNode root, JsonNode entity, String qid, String propId) {
        // 尝试中文
        JsonNode labels = root.path("entities").path(qid).path("claims").path(propId);
        if (labels.size() > 0) {
            JsonNode mainsnak = labels.get(0).path("mainsnak");
            if ("value".equals(mainsnak.path("snaktype").asText())) {
                String propLabel = mainsnak.path("property").asText(propId);
                return propLabel;
            }
        }
        return propId;
    }

    private String cleanPropLabel(String label) {
        return switch (label) {
            case "P31" -> "实例类型";
            case "P527" -> "组成部分";
            case "P361" -> "属于";
            case "P279" -> "子类";
            case "P366" -> "用途";
            case "P921" -> "主题";
            default -> label;
        };
    }

    public record WikidataEntity(String qid, String label, String description, String url) {}
}
