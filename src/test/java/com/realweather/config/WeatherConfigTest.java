package com.realweather.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WeatherConfigTest {
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    @Test
    @DisplayName("Verify default configuration values")
    void testDefaultValues() {
        WeatherConfig config = new WeatherConfig();
        config.validate();

        assertTrue(config.isEnabled());
        assertEquals("open-meteo", config.getWeatherProvider());
        assertEquals("London, United Kingdom", config.getLocationName());
        assertEquals(51.5074, config.getLatitude(), 0.0001);
        assertEquals(-0.1278, config.getLongitude(), 0.0001);
        assertEquals(15, config.getUpdateIntervalMinutes());
        assertTrue(config.isSyncRain());
        assertTrue(config.isSyncThunder());
        assertTrue(config.isSyncSnow());
        assertEquals(10, config.getApiTimeoutSeconds());
        assertEquals(60, config.getRetryIntervalSeconds());
        assertEquals(30, config.getCacheDurationMinutes());
        assertFalse(config.isDebugLogging());
    }

    @Test
    @DisplayName("Verify coordinate clamping for out-of-range values")
    void testCoordinateClamping() {
        WeatherConfig config = new WeatherConfig();
        config.setLatitude(120.0);
        config.setLongitude(-200.0);
        config.validate();

        assertEquals(90.0, config.getLatitude(), 0.0001);
        assertEquals(-180.0, config.getLongitude(), 0.0001);

        config.setLatitude(-150.0);
        config.setLongitude(300.0);
        config.validate();

        assertEquals(-90.0, config.getLatitude(), 0.0001);
        assertEquals(180.0, config.getLongitude(), 0.0001);
    }

    @Test
    @DisplayName("Verify NaN and Infinite coordinates are sanitized to valid values")
    void testSanitizesNaNAndInfiniteCoordinates() {
        WeatherConfig config = new WeatherConfig();
        config.setLatitude(Double.NaN);
        config.setLongitude(Double.POSITIVE_INFINITY);
        config.validate();

        assertFalse(Double.isNaN(config.getLatitude()));
        assertFalse(Double.isInfinite(config.getLongitude()));
        assertEquals(0.0, config.getLatitude(), 0.0001);
        assertEquals(0.0, config.getLongitude(), 0.0001);

        config.setLatitude(Double.NEGATIVE_INFINITY);
        config.setLongitude(Double.NaN);
        config.validate();

        assertEquals(0.0, config.getLatitude(), 0.0001);
        assertEquals(0.0, config.getLongitude(), 0.0001);
    }

    @Test
    @DisplayName("Verify update interval and timeout constraints")
    void testIntervalValidation() {
        WeatherConfig config = new WeatherConfig();
        config.setUpdateIntervalMinutes(-5);
        config.setApiTimeoutSeconds(0);
        config.setRetryIntervalSeconds(2);
        config.setCacheDurationMinutes(-10);
        config.validate();

        assertEquals(15, config.getUpdateIntervalMinutes());
        assertEquals(10, config.getApiTimeoutSeconds());
        assertEquals(60, config.getRetryIntervalSeconds());
        assertEquals(30, config.getCacheDurationMinutes());
    }

    @Test
    @DisplayName("Verify JSON serialization and deserialization roundtrip")
    void testJsonRoundtrip() {
        WeatherConfig original = new WeatherConfig();
        original.setLocationName("Tokyo, Japan");
        original.setLatitude(35.6764);
        original.setLongitude(139.6500);
        original.setUpdateIntervalMinutes(30);
        original.setDebugLogging(true);

        String json = gson.toJson(original);
        assertNotNull(json);
        assertTrue(json.contains("Tokyo, Japan"));

        WeatherConfig deserialized = gson.fromJson(json, WeatherConfig.class);
        assertNotNull(deserialized);
        deserialized.validate();

        assertEquals("Tokyo, Japan", deserialized.getLocationName());
        assertEquals(35.6764, deserialized.getLatitude(), 0.0001);
        assertEquals(139.6500, deserialized.getLongitude(), 0.0001);
        assertEquals(30, deserialized.getUpdateIntervalMinutes());
        assertTrue(deserialized.isDebugLogging());
    }

    @Test
    @DisplayName("Verify strict latitude and longitude parsing rejects out-of-range, NaN, Infinite, and invalid inputs")
    void testStrictCoordinateParsing() {
        // Valid boundary & decimal values
        assertEquals(-90.0, WeatherConfig.parseLatitude("-90"), 0.0001);
        assertEquals(90.0, WeatherConfig.parseLatitude("90.0"), 0.0001);
        assertEquals(22.7167, WeatherConfig.parseLatitude(" 22.7167 "), 0.0001);
        assertEquals(-180.0, WeatherConfig.parseLongitude("-180"), 0.0001);
        assertEquals(180.0, WeatherConfig.parseLongitude("180.0"), 0.0001);
        assertEquals(88.35, WeatherConfig.parseLongitude(" 88.35 "), 0.0001);

        // Invalid latitudes
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("90.001"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("-90.001"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("NaN"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("Infinity"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("-Infinity"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("not-a-number"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude("  "));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLatitude(null));

        // Invalid longitudes
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude("180.001"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude("-180.001"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude("NaN"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude("Infinity"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude("-Infinity"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude("xyz"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude(""));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseLongitude(null));
    }

    @Test
    @DisplayName("Verify strict update interval parsing and strict config validation")
    void testStrictIntervalAndConfigValidation() {
        assertEquals(1, WeatherConfig.parseUpdateIntervalMinutes("1"));
        assertEquals(60, WeatherConfig.parseUpdateIntervalMinutes(" 60 "));

        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseUpdateIntervalMinutes("0"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseUpdateIntervalMinutes("-5"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseUpdateIntervalMinutes("12.5"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseUpdateIntervalMinutes("abc"));
        assertThrows(IllegalArgumentException.class, () -> WeatherConfig.parseUpdateIntervalMinutes(""));

        WeatherConfig valid = new WeatherConfig();
        assertDoesNotThrow(valid::validateStrict);

        WeatherConfig copy = valid.copy();
        assertEquals(valid, copy);
        assertNotSame(valid, copy);
    }
}
