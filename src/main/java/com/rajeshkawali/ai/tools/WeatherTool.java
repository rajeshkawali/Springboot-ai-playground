package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Deterministic mock weather, not a real forecast - swap the body of {@link #getWeather} for a
 * call to a real provider (e.g. Open-Meteo, OpenWeatherMap) to make this a genuine integration.
 * Kept mock here so the module needs no external API key to demonstrate the tool-calling shape.
 */
@Component
public class WeatherTool {

    private static final String[] CONDITIONS = {"sunny", "cloudy", "rainy", "windy", "clear"};

    @Tool(description = "Get simulated current weather conditions for a city (mock data, not a real forecast)")
    public String getWeather(@ToolParam(description = "city name, e.g. 'Paris'") String city) {
        int seed = Math.abs(city.toLowerCase(Locale.ROOT).hashCode());
        int tempCelsius = 5 + (seed % 30);
        String condition = CONDITIONS[seed % CONDITIONS.length];
        return "Simulated weather for %s: %d°C, %s. (mock data)".formatted(city, tempCelsius, condition);
    }
}
