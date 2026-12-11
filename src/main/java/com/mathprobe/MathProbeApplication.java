package com.mathprobe;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/**
 * 应用启动入口。
 *
 * <p>启动后同时承载 REST API 与前端静态资源（同源部署，离线可用）。</p>
 *
 * @author mathprobe
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MathProbeApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(MathProbeApplication.class);

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(MathProbeApplication.class, args);
        Environment environment = context.getEnvironment();
        String port = environment.getProperty("server.port", "8080");
        LOGGER.info("MathProbe started, open http://127.0.0.1:{}/", port);
    }
}
