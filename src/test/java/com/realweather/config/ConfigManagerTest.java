package com.realweather.config;

import com.realweather.RealWeather;
import com.realweather.api.WeatherProvider;
import com.realweather.api.WeatherSnapshot;
import com.realweather.server.WeatherController;
import com.realweather.server.WeatherManager;
import com.realweather.server.WeatherState;
import com.realweather.weather.WeatherCondition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ConfigManagerTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Verify saving and reloading configuration roundtrips cleanly through realweather.json")
    void testSaveAndReloadConfiguration() throws Exception {
        Path configFile = tempDir.resolve("realweather.json");
        ConfigManager manager = new ConfigManager(configFile);

        WeatherConfig updated = manager.getConfig().copy();
        updated.setEnabled(false);
        updated.setLocationName("Toronto, Ontario, Canada");
        updated.setLatitude(43.6532);
        updated.setLongitude(-79.3832);
        updated.setUpdateIntervalMinutes(10);
        updated.setSyncRain(true);
        updated.setSyncThunder(false);
        updated.setSyncSnow(true);
        updated.setDebugLogging(true);
        updated.setRetryIntervalSeconds(45);

        manager.saveValidatedConfig(updated);
        assertTrue(Files.exists(configFile), "realweather.json must exist after save");

        // Verify live config matches saved values
        assertEquals(updated, manager.getConfig());

        // Reload with a fresh ConfigManager instance reading from the same file
        ConfigManager reloadedManager = new ConfigManager(configFile);
        reloadedManager.loadConfig();
        WeatherConfig reloaded = reloadedManager.getConfig();

        assertFalse(reloaded.isEnabled());
        assertEquals("Toronto, Ontario, Canada", reloaded.getLocationName());
        assertEquals(43.6532, reloaded.getLatitude(), 0.0001);
        assertEquals(-79.3832, reloaded.getLongitude(), 0.0001);
        assertEquals(10, reloaded.getUpdateIntervalMinutes());
        assertTrue(reloaded.isSyncRain());
        assertFalse(reloaded.isSyncThunder());
        assertTrue(reloaded.isSyncSnow());
        assertTrue(reloaded.isDebugLogging());
        assertEquals(45, reloaded.getRetryIntervalSeconds());
        assertEquals("open-meteo", reloaded.getWeatherProvider());
    }

    @Test
    @DisplayName("Verify invalid configuration input does not overwrite existing in-memory or disk settings")
    void testInvalidInputDoesNotOverwriteExistingSettings() throws Exception {
        Path configFile = tempDir.resolve("realweather.json");
        ConfigManager manager = new ConfigManager(configFile);

        WeatherConfig initial = new WeatherConfig();
        initial.setLocationName("Paris, France");
        initial.setLatitude(48.8566);
        initial.setLongitude(2.3522);
        initial.setUpdateIntervalMinutes(20);
        manager.saveValidatedConfig(initial);

        String originalJson = Files.readString(configFile, StandardCharsets.UTF_8);

        // Attempt 1: Out-of-range latitude
        WeatherConfig badLat = manager.getConfig().copy();
        badLat.setLatitude(95.0);
        assertThrows(IllegalArgumentException.class, () -> manager.saveValidatedConfig(badLat));

        // Attempt 2: NaN longitude
        WeatherConfig nanLon = manager.getConfig().copy();
        nanLon.setLongitude(Double.NaN);
        assertThrows(IllegalArgumentException.class, () -> manager.saveValidatedConfig(nanLon));

        // Attempt 3: Infinite latitude
        WeatherConfig infLat = manager.getConfig().copy();
        infLat.setLatitude(Double.POSITIVE_INFINITY);
        assertThrows(IllegalArgumentException.class, () -> manager.saveValidatedConfig(infLat));

        // Attempt 4: Invalid update interval
        WeatherConfig badInterval = manager.getConfig().copy();
        badInterval.setUpdateIntervalMinutes(0);
        assertThrows(IllegalArgumentException.class, () -> manager.saveValidatedConfig(badInterval));

        // Attempt 5: Blank location name
        WeatherConfig blankName = manager.getConfig().copy();
        blankName.setLocationName("   ");
        assertThrows(IllegalArgumentException.class, () -> manager.saveValidatedConfig(blankName));

        // Assert neither in-memory state nor disk file changed
        assertEquals("Paris, France", manager.getConfig().getLocationName());
        assertEquals(48.8566, manager.getConfig().getLatitude(), 0.0001);
        assertEquals(2.3522, manager.getConfig().getLongitude(), 0.0001);
        assertEquals(20, manager.getConfig().getUpdateIntervalMinutes());
        assertEquals(originalJson, Files.readString(configFile, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Verify changing location while request is in flight invalidates stale request and triggers new sync")
    void testChangingLocationDuringInFlightInvalidatesAndResyncs() throws Exception {
        Path configFile = tempDir.resolve("realweather.json");
        ConfigManager configManager = new ConfigManager(configFile);

        WeatherConfig londonConfig = configManager.getConfig().copy();
        londonConfig.setLocationName("London, United Kingdom");
        londonConfig.setLatitude(51.5074);
        londonConfig.setLongitude(-0.1278);
        configManager.saveValidatedConfig(londonConfig);

        CompletableFuture<WeatherSnapshot> oldInFlightFuture = new CompletableFuture<>();
        CompletableFuture<WeatherSnapshot> newTokyoFuture = new CompletableFuture<>();
        Queue<CompletableFuture<WeatherSnapshot>> queue = new ConcurrentLinkedQueue<>();
        queue.add(oldInFlightFuture);
        queue.add(newTokyoFuture);
        AtomicInteger callCount = new AtomicInteger(0);

        WeatherProvider provider = new WeatherProvider() {
            @Override
            public String getId() { return "mock"; }
            @Override
            public String getName() { return "Mock"; }
            @Override
            public CompletableFuture<WeatherSnapshot> getCurrentWeather(double lat, double lon) {
                return getCurrentWeather(lat, lon, false);
            }
            @Override
            public CompletableFuture<WeatherSnapshot> getCurrentWeather(double lat, double lon, boolean forceRefresh) {
                callCount.incrementAndGet();
                return queue.poll();
            }
            @Override
            public Optional<WeatherSnapshot> getCachedWeather(double lat, double lon) {
                return Optional.empty();
            }
        };

        WeatherManager weatherManager = new WeatherManager(provider, new WeatherController());

        // 1. Start initial in-flight sync for London
        CompletableFuture<WeatherState> firstSync = weatherManager.syncWeather(null, configManager.getConfig(), false);
        assertTrue(weatherManager.isSyncing());
        assertEquals(1, callCount.get());

        // 2. Administrator changes location to Tokyo via config update while London request is still pending
        WeatherConfig tokyoConfig = configManager.getConfig().copy();
        tokyoConfig.setLocationName("Tokyo, Japan");
        tokyoConfig.setLatitude(35.6762);
        tokyoConfig.setLongitude(139.6503);

        RealWeather.applyAndSyncConfig(configManager, weatherManager, null, tokyoConfig);

        // New location was saved & a fresh sync was triggered without being blocked by old request
        assertEquals("Tokyo, Japan", configManager.getConfig().getLocationName());
        assertEquals(2, callCount.get(), "Location update must trigger a fresh sync immediately");
        assertTrue(weatherManager.isSyncing());

        // 3. Old London request arrives late with RAIN
        Instant now = Instant.now();
        oldInFlightFuture.complete(new WeatherSnapshot(
                51.5074, -0.1278,
                61, 12.0, null, null, 3.0, 3.0, 0.0, 0.0, 100.0, null, null, now, "UTC", now
        ));
        firstSync.get();

        // Stale London weather must NOT be applied
        assertTrue(weatherManager.getWeatherState().getLatestSnapshot().isEmpty(),
                "Stale in-flight response for old location must be discarded");
        assertTrue(weatherManager.isSyncing(),
                "Completion of invalidated request must not clear active sync flag for new location");

        // 4. New Tokyo request arrives with CLEAR
        newTokyoFuture.complete(new WeatherSnapshot(
                35.6762, 139.6503,
                0, 24.0, null, null, 0.0, 0.0, 0.0, 0.0, 5.0, null, null, now, "Asia/Tokyo", now
        ));
        // Wait briefly for async completion on newTokyoFuture
        long deadline = System.currentTimeMillis() + 3000;
        while (weatherManager.isSyncing() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }

        WeatherState finalState = weatherManager.getWeatherState();
        assertEquals(WeatherState.SyncStatus.SUCCESS, finalState.getSyncStatus());
        assertEquals(WeatherCondition.CLEAR, finalState.getCurrentAppliedCondition());
        assertEquals(35.6762, finalState.getLatestSnapshot().orElseThrow().getLatitude(), 0.0001);
        assertEquals(139.6503, finalState.getLatestSnapshot().orElseThrow().getLongitude(), 0.0001);
    }

    @Test
    @DisplayName("Verify configuration changes trigger synchronization when enabled and skip when disabled")
    void testConfigurationChangeSyncTrigger() throws Exception {
        Path configFile = tempDir.resolve("realweather.json");
        ConfigManager configManager = new ConfigManager(configFile);
        AtomicInteger callCount = new AtomicInteger(0);
        AtomicInteger forceCount = new AtomicInteger(0);

        Instant now = Instant.now();
        WeatherProvider provider = new WeatherProvider() {
            @Override
            public String getId() { return "mock"; }
            @Override
            public String getName() { return "Mock"; }
            @Override
            public CompletableFuture<WeatherSnapshot> getCurrentWeather(double lat, double lon) {
                return getCurrentWeather(lat, lon, false);
            }
            @Override
            public CompletableFuture<WeatherSnapshot> getCurrentWeather(double lat, double lon, boolean forceRefresh) {
                callCount.incrementAndGet();
                if (forceRefresh) {
                    forceCount.incrementAndGet();
                }
                return CompletableFuture.completedFuture(new WeatherSnapshot(
                        lat, lon, 95, 28.0, null, null, 5.0, 5.0, 0.0, 0.0, 90.0, null, null, now, "UTC", now
                ));
            }
            @Override
            public Optional<WeatherSnapshot> getCachedWeather(double lat, double lon) {
                return Optional.empty();
            }
        };

        WeatherManager weatherManager = new WeatherManager(provider, new WeatherController());

        // Disabled config save must NOT trigger API sync
        WeatherConfig disabledConfig = configManager.getConfig().copy();
        disabledConfig.setEnabled(false);
        disabledConfig.setLocationName("Toronto, Canada");
        disabledConfig.setLatitude(43.6532);
        disabledConfig.setLongitude(-79.3832);
        RealWeather.applyAndSyncConfig(configManager, weatherManager, null, disabledConfig);
        assertEquals(0, callCount.get());

        // Enabling via config change triggers forced sync immediately
        WeatherConfig enabledConfig = configManager.getConfig().copy();
        enabledConfig.setEnabled(true);
        RealWeather.applyAndSyncConfig(configManager, weatherManager, null, enabledConfig);

        assertEquals(1, callCount.get());
        assertEquals(1, forceCount.get());
        assertEquals(WeatherCondition.THUNDERSTORM, weatherManager.getWeatherState().getCurrentAppliedCondition());
    }
}
