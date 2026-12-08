package com.daimler.dna.airflow.app.main.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPatternParser;

import springfox.documentation.spring.web.plugins.WebMvcRequestHandlerProvider;

public class SpringfoxCompatibilityConfigTest {

	@Test
	public void filtersOnlyParsedMappingsFromSpringfox() {
		RequestMappingHandlerMapping antMapping = new RequestMappingHandlerMapping();
		RequestMappingHandlerMapping parsedMapping = new RequestMappingHandlerMapping();
		parsedMapping.setPatternParser(new PathPatternParser());
		List<RequestMappingInfoHandlerMapping> mappings = new ArrayList<>(List.of(antMapping, parsedMapping));
		WebMvcRequestHandlerProvider provider = new WebMvcRequestHandlerProvider(null, mappings);

		var postProcessor = SpringfoxCompatibilityConfig.springfoxHandlerMappingsPostProcessor();
		assertSame(parsedMapping, postProcessor.postProcessAfterInitialization(parsedMapping, "parsedMapping"));
		assertSame(provider, postProcessor.postProcessAfterInitialization(provider, "provider"));

		assertEquals(List.of(antMapping), mappings);
		assertNotNull(parsedMapping.getPatternParser());
	}
}
