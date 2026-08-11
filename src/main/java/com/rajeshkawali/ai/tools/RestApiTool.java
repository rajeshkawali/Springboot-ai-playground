package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Calls a real, public, no-auth-required REST API (GitHub's) to demonstrate a tool backed by
 * an external HTTP service, as opposed to {@link WeatherTool}'s mock data.
 */
@Component
public class RestApiTool {

    private final RestClient restClient;

    public RestApiTool(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.baseUrl("https://api.github.com").build();
    }

    @Tool(description = "Look up public information about a GitHub repository: stars, primary language, description")
    public String getGitHubRepoInfo(
            @ToolParam(description = "repository owner, e.g. 'spring-projects'") String owner,
            @ToolParam(description = "repository name, e.g. 'spring-boot'") String repo) {
        try {
            Map<?, ?> response = restClient.get()
                    .uri("/repos/{owner}/{repo}", owner, repo)
                    .retrieve()
                    .body(Map.class);
            if (response == null) {
                return "Repository not found: " + owner + "/" + repo;
            }
            return "%s/%s: %s stars, language=%s, description=%s".formatted(
                    owner, repo, response.get("stargazers_count"), response.get("language"), response.get("description"));
        } catch (Exception ex) {
            return "Could not fetch repository info for " + owner + "/" + repo + ": " + ex.getMessage();
        }
    }
}
