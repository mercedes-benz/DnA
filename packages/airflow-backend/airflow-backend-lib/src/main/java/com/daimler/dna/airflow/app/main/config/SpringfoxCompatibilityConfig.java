package com.daimler.dna.airflow.app.main.config;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping;

import springfox.documentation.spring.web.plugins.WebMvcRequestHandlerProvider;

@Configuration(proxyBeanMethods = false)
public class SpringfoxCompatibilityConfig {

	@Bean
	static BeanPostProcessor springfoxHandlerMappingsPostProcessor() {
		Field handlerMappings = Objects.requireNonNull(
				ReflectionUtils.findField(WebMvcRequestHandlerProvider.class, "handlerMappings"),
				"Springfox WebMvcRequestHandlerProvider.handlerMappings not found");
		ReflectionUtils.makeAccessible(handlerMappings);

		return new BeanPostProcessor() {
			@Override
			public Object postProcessAfterInitialization(Object bean, String beanName) {
				if (bean instanceof WebMvcRequestHandlerProvider) {
					List<?> mappings = (List<?>) ReflectionUtils.getField(handlerMappings, bean);
					mappings.removeIf(mapping -> mapping instanceof RequestMappingInfoHandlerMapping
							&& ((RequestMappingInfoHandlerMapping) mapping).getPatternParser() != null);
				}
				return bean;
			}
		};
	}
}
