package cn.lightr.ai.core.autoconfigure;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Light AI Banner 打印器
 *
 * @author Lightr
 */
@Slf4j
public class LightAiBannerPrinter implements ApplicationListener<ApplicationReadyEvent> {

    private static final String BANNER_FILE = "light-ai-banner.txt";
    private static final String ANSI_GREEN = "\u001B[32m";
    private static final String ANSI_CYAN = "\u001B[36m";
    private static final String ANSI_YELLOW = "\u001B[33m";
    private static final String ANSI_RESET = "\u001B[0m";

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        printBanner();
    }

    private void printBanner() {
        try {
            String banner = loadBanner();
            String version = getVersion();
            String springBootVersion = getSpringBootVersion();
            String springAiVersion = getSpringAiVersion();

            StringBuilder sb = new StringBuilder("\n");
            sb.append(ANSI_GREEN).append(banner).append(ANSI_RESET).append("\n");
            sb.append(ANSI_CYAN).append("  :: Light AI ::").append(ANSI_RESET);
            sb.append(ANSI_YELLOW).append("  (v").append(version).append(")").append(ANSI_RESET).append("\n");
            sb.append(ANSI_CYAN).append("  Spring Boot: ").append(springBootVersion).append(ANSI_RESET).append("\n");
            sb.append(ANSI_CYAN).append("  Spring AI: ").append(springAiVersion).append(ANSI_RESET).append("\n");
            sb.append(ANSI_GREEN).append("  Status: ").append("Started successfully!").append(ANSI_RESET).append("\n");

            System.out.println(sb);

        } catch (Exception e) {
            log.warn("Failed to print Light AI banner: {}", e.getMessage());
        }
    }

    private String loadBanner() throws IOException {
        ClassPathResource resource = new ClassPathResource(BANNER_FILE);
        if (!resource.exists()) {
            return "Light AI";
        }

        StringBuilder banner = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                banner.append(line).append("\n");
            }
        }
        return banner.toString();
    }

    private String getVersion() {
        try {
            Properties props = new Properties();
            ClassPathResource resource = new ClassPathResource("META-INF/maven/cn.lightr/light-ai/pom.properties");
            if (resource.exists()) {
                props.load(resource.getInputStream());
                return props.getProperty("version", "1.0.0");
            }
        } catch (Exception e) {
            log.debug("Could not load version from pom.properties: {}", e.getMessage());
        }
        return "1.0.0";
    }

    private String getSpringBootVersion() {
        try {
            return org.springframework.boot.SpringBootVersion.getVersion();
        } catch (Exception e) {
            return "Unknown";
        }
    }

    private String getSpringAiVersion() {
        try {
            // 尝试读取 Spring AI 的版本信息
            Package pkg = org.springframework.ai.chat.model.ChatModel.class.getPackage();
            if (pkg != null && pkg.getImplementationVersion() != null) {
                return pkg.getImplementationVersion();
            }
        } catch (Exception e) {
            log.debug("Could not determine Spring AI version: {}", e.getMessage());
        }
        return "1.1.0";
    }
}
