package io.r0ad.echobook;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;

/** 仅供 @WebMvcTest 定位配置；不参与生产启动。 */
@SpringBootConfiguration
@EnableAutoConfiguration
public class TestApplication {}
