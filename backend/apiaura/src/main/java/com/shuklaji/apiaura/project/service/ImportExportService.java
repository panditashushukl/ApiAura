package com.shuklaji.apiaura.project.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.entity.Project;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ImportExportService {

    private final ProjectAccessHelper projectAccessHelper;
    private final FolderRepository folderRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final ObjectMapper objectMapper;
    private final AuditEventPublisher auditPublisher;

    @Transactional
    public Map<String, Object> importCollection(UUID projectId, UUID userId, String format, String rawJson) {
        Project project = projectAccessHelper.requireEditor(projectId, userId);
        if (rawJson == null || rawJson.isBlank()) {
            throw new BadRequestException("Import content cannot be empty");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawJson);
        } catch (Exception ex) {
            throw new BadRequestException("Invalid JSON content: " + ex.getMessage());
        }

        String normalizedFormat = format != null ? format.trim().toUpperCase() : "POSTMAN";
        int foldersCreated = 0;
        int apisCreated = 0;

        if ("OPENAPI".equals(normalizedFormat) || root.has("openapi") || root.has("paths")) {
            Folder defaultFolder = saveFolder(project, "OpenAPI Endpoints", 0);
            foldersCreated++;

            String serverUrl = "";
            if (root.path("servers").isArray() && !root.path("servers").isEmpty()) {
                serverUrl = root.path("servers").get(0).path("url").asString("");
            }

            JsonNode paths = root.path("paths");
            if (paths.isObject()) {
                int sort = 0;
                for (Map.Entry<String, JsonNode> pathEntry : paths.properties()) {
                    String path = pathEntry.getKey();
                    JsonNode methodsNode = pathEntry.getValue();
                    if (!methodsNode.isObject()) continue;

                    for (Map.Entry<String, JsonNode> methodEntry : methodsNode.properties()) {
                        HttpMethod method = parseMethod(methodEntry.getKey());
                        if (method == null) continue;

                        JsonNode op = methodEntry.getValue();
                        String name = op.path("summary").asString(op.path("operationId").asString(method.name() + " " + path));
                        ApiEndpoint api = new ApiEndpoint();
                        api.setFolder(defaultFolder);
                        api.setName(truncate(name, 150));
                        api.setDescription(truncate(op.path("description").asString(""), 1000));
                        api.setMethod(method);
                        api.setUrl(serverUrl + path);
                        api.setSortOrder(sort++);
                        apiEndpointRepository.save(api);
                        apisCreated++;
                    }
                }
            }
        } else {
            JsonNode items = root.path("item");
            if (!items.isArray()) {
                throw new BadRequestException("Invalid Postman collection: missing 'item' array");
            }
            Folder rootFallbackFolder = null;
            int folderSort = 0;
            int apiSort = 0;

            for (JsonNode item : items) {
                if (item.has("item") && item.get("item").isArray()) {
                    Folder folder = saveFolder(project, truncate(item.path("name").asString("Imported Folder"), 150), folderSort++);
                    foldersCreated++;
                    int subSort = 0;
                    for (JsonNode subItem : item.get("item")) {
                        if (subItem.has("request")) {
                            savePostmanRequest(folder, subItem, subSort++);
                            apisCreated++;
                        }
                    }
                } else if (item.has("request")) {
                    if (rootFallbackFolder == null) {
                        rootFallbackFolder = saveFolder(project, truncate(root.path("info").path("name").asString("Imported Collection"), 150), folderSort++);
                        foldersCreated++;
                    }
                    savePostmanRequest(rootFallbackFolder, item, apiSort++);
                    apisCreated++;
                }
            }
        }

        Map<String, Object> summary = Map.of(
                "format", normalizedFormat,
                "foldersCreated", foldersCreated,
                "apisCreated", apisCreated
        );
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                projectId, AuditEntityType.PROJECT, projectId, project.getName(),
                AuditAction.IMPORTED, userId, null, summary
        );
        return Map.of(
                "foldersCreated", foldersCreated,
                "apisCreated", apisCreated
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> exportPostmanCollection(UUID projectId, UUID userId) {
        Project project = projectAccessHelper.requireMember(projectId, userId);
        List<Folder> folders = folderRepository.findAllByProjectIdOrderBySortOrderAsc(projectId);

        List<Map<String, Object>> folderItems = new ArrayList<>();
        for (Folder folder : folders) {
            List<ApiEndpoint> apis = apiEndpointRepository.findAllByFolderIdOrderBySortOrderAsc(folder.getId());
            List<Map<String, Object>> apiItems = new ArrayList<>();
            for (ApiEndpoint api : apis) {
                List<Map<String, Object>> headers = new ArrayList<>();
                if (api.getHeaders() != null) {
                    api.getHeaders().forEach((k, v) -> headers.add(Map.of("key", k, "value", String.valueOf(v))));
                }
                Map<String, Object> req = new LinkedHashMap<>();
                req.put("method", api.getMethod().name());
                req.put("header", headers);
                req.put("url", Map.of("raw", api.getUrl()));
                if (api.getBody() != null && !api.getBody().isBlank()) {
                    req.put("body", Map.of("mode", "raw", "raw", api.getBody()));
                }
                apiItems.add(Map.of("name", api.getName(), "request", req));
            }
            folderItems.add(Map.of("name", folder.getName(), "item", apiItems));
        }

        Map<String, Object> collection = new LinkedHashMap<>();
        collection.put("info", Map.of(
                "name", project.getName(),
                "schema", "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"
        ));
        collection.put("item", folderItems);
        return collection;
    }

    private Folder saveFolder(Project project, String name, int sortOrder) {
        Folder f = new Folder();
        f.setProject(project);
        f.setName(name);
        f.setSortOrder(sortOrder);
        return folderRepository.save(f);
    }

    private void savePostmanRequest(Folder folder, JsonNode item, int sortOrder) {
        JsonNode req = item.path("request");
        HttpMethod method = parseMethod(req.path("method").asString("GET"));
        if (method == null) method = HttpMethod.GET;

        String url = req.path("url").isTextual()
                ? req.path("url").asString("")
                : req.path("url").path("raw").asString("http://localhost:8080");

        Map<String, Object> headers = new LinkedHashMap<>();
        if (req.path("header").isArray()) {
            for (JsonNode h : req.path("header")) {
                String k = h.path("key").asString("");
                if (!k.isBlank()) headers.put(k, h.path("value").asString(""));
            }
        }

        String body = req.path("body").path("raw").asString(null);

        ApiEndpoint api = new ApiEndpoint();
        api.setFolder(folder);
        api.setName(truncate(item.path("name").asString("Imported API"), 150));
        api.setMethod(method);
        api.setUrl(truncate(url, 2000));
        api.setHeaders(headers.isEmpty() ? null : headers);
        api.setBody(body);
        api.setSortOrder(sortOrder);
        apiEndpointRepository.save(api);
    }

    private HttpMethod parseMethod(String raw) {
        if (raw == null) return null;
        try {
            return HttpMethod.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }
}
