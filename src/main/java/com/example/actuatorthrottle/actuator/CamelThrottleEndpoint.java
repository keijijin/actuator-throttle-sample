package com.example.actuatorthrottle.actuator;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.apache.camel.CamelContext;
import org.apache.camel.model.Model;
import org.apache.camel.model.ExpressionSubElementDefinition;
import org.apache.camel.model.ProcessorDefinition;
import org.apache.camel.model.RouteDefinition;
import org.apache.camel.model.ThrottleDefinition;
import org.apache.camel.model.language.ExpressionDefinition;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@Endpoint(id = "camelthrottle")
public class CamelThrottleEndpoint {

    private final CamelContext camelContext;

    public CamelThrottleEndpoint(CamelContext camelContext) {
        this.camelContext = camelContext;
    }

    @ReadOperation
    public Map<String, Object> throttles(@Nullable String routeId) {
        List<Map<String, Object>> routes = new ArrayList<>();
        Model model = camelContext.getCamelContextExtension().getContextPlugin(Model.class);

        for (RouteDefinition routeDefinition : model.getRouteDefinitions()) {
            String currentRouteId = routeDefinition.getId();
            if (StringUtils.hasText(routeId) && !Objects.equals(routeId, currentRouteId)) {
                continue;
            }

            List<Map<String, Object>> throttleSteps = new ArrayList<>();
            collectThrottleSteps(currentRouteId, routeDefinition.getOutputs(), throttleSteps);

            Map<String, Object> routeInfo = new LinkedHashMap<>();
            routeInfo.put("routeId", currentRouteId);
            routeInfo.put("inputUri", safeToString(routeDefinition.getInput()));
            routeInfo.put("throttles", throttleSteps);
            routes.add(routeInfo);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("routeFilter", StringUtils.hasText(routeId) ? routeId : null);
        response.put("routeCount", routes.size());
        response.put("routes", routes);
        return response;
    }

    private void collectThrottleSteps(
        String routeId,
        List<ProcessorDefinition<?>> definitions,
        List<Map<String, Object>> collector
    ) {
        for (ProcessorDefinition<?> definition : definitions) {
            if (definition instanceof ThrottleDefinition throttleDefinition) {
                collector.add(toThrottleInfo(routeId, throttleDefinition));
            }
            collectThrottleSteps(routeId, definition.getOutputs(), collector);
        }
    }

    private Map<String, Object> toThrottleInfo(String routeId, ThrottleDefinition throttleDefinition) {
        String maxRequestsRaw = expressionText(throttleDefinition.getExpression());
        String timePeriodRaw = throttleDefinition.getTimePeriodMillis();
        String correlationRaw = expressionText(throttleDefinition.getCorrelationExpression());
        String executorServiceRef = throttleDefinition.getExecutorService();
        String mode = throttleDefinition.getMode();
        String asyncDelayed = throttleDefinition.getAsyncDelayed();

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("routeId", routeId);
        info.put("throttleId", throttleDefinition.getId());
        info.put("maxRequestsRaw", maxRequestsRaw);
        info.put("maxRequestsPropertyKey", extractPropertyKey(maxRequestsRaw));
        info.put("maxRequestsResolved", resolvePlaceholders(maxRequestsRaw));
        info.put("timePeriodMillisRaw", timePeriodRaw);
        info.put("timePeriodMillisPropertyKey", extractPropertyKey(timePeriodRaw));
        info.put("timePeriodMillisResolved", resolvePlaceholders(timePeriodRaw));
        info.put("correlationExpressionRaw", correlationRaw);
        info.put("executorService", executorServiceRef);
        info.put("mode", mode);
        info.put("asyncDelayed", asyncDelayed);
        return info;
    }

    private Object readProperty(Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            return method.invoke(target);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String expressionText(Object value) {
        if (value == null) {
            return null;
        }

        if (value instanceof ExpressionDefinition expressionDefinition) {
            return expressionDefinition.getExpression();
        }

        if (value instanceof ExpressionSubElementDefinition expressionSubElementDefinition) {
            return expressionText(expressionSubElementDefinition.getExpressionType());
        }

        Object expressionValue = readProperty(value, "getExpressionValue");
        if (expressionValue != null) {
            return expressionValue.toString();
        }

        Object expression = readProperty(value, "getExpression");
        if (expression != null && !expression.equals(value)) {
            return expression.toString();
        }

        return value.toString();
    }

    private String resolvePlaceholders(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return rawValue;
        }
        try {
            return camelContext.resolvePropertyPlaceholders(rawValue);
        } catch (Exception ignored) {
            return rawValue;
        }
    }

    private String extractPropertyKey(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return null;
        }

        String trimmed = rawValue.trim();
        if (trimmed.startsWith("{{") && trimmed.endsWith("}}") && trimmed.length() > 4) {
            return trimmed.substring(2, trimmed.length() - 2).trim();
        }

        return null;
    }

    private String safeToString(Object value) {
        return value == null ? null : value.toString();
    }
}
