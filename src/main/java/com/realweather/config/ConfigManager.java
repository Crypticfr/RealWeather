package com.realweather.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.realweather.RealWeather;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Objects;

public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String CONFIG_FILE_NAME = "realweather.json";

    private final Path configPath;
    private volatile WeatherConfig currentConfig;

    public ConfigManager() {
        this(FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME));
    }

    public ConfigManager(Path configPath) {
        this.configPath = Objects.requireNonNull(configPath, "configPath cannot be null");
        this.currentConfig = new WeatherConfig();
    }

    public Path getConfigPath() {
        return configPath;
    }

    public WeatherConfig getConfig() {
        return currentConfig;
    }

    public synchronized void setConfig(WeatherConfig newConfig) {
        if (newConfig != null) {
            newConfig.validate();
            this.currentConfig = newConfig;
        }
    }

    public synchronized void loadConfig() {
        if (!Files.exists(configPath)) {
            RealWeather.LOGGER.info("Config file not found at {}, creating default configuration...", configPath);
            this.currentConfig = new WeatherConfig();
            this.currentConfig.validate();
            saveConfig();
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            WeatherConfig loaded = GSON.fromJson(reader, WeatherConfig.class);
            if (loaded == null) {
                RealWeather.LOGGER.warn("Config file was empty, creating default configuration.");
                this.currentConfig = new WeatherConfig();
            } else {
                loaded.validate();
                this.currentConfig = loaded;
                RealWeather.LOGGER.info("Loaded configuration successfully from {}.", configPath);
            }
        } catch (Exception e) {
            RealWeather.LOGGER.error("Failed to parse config file: {}. Backing up corrupted file and writing defaults.", e.getMessage());
            backupCorruptedConfig();
            this.currentConfig = new WeatherConfig();
            this.currentConfig.validate();
            saveConfig();
        }
    }

    public synchronized void saveConfig() {
        try {
            writeConfigAtomically(currentConfig);
            RealWeather.LOGGER.info("Saved configuration to {}.", configPath);
        } catch (IOException e) {
            RealWeather.LOGGER.error("Failed to save configuration to {}: {}", configPath, e.getMessage());
        }
    }

    public synchronized void saveValidatedConfig(WeatherConfig newConfig) throws IOException {
        if (newConfig == null) {
            throw new IllegalArgumentException("Configuration cannot be null.");
        }
        WeatherConfig candidate = newConfig.copy();
        candidate.validateStrict();

        writeConfigAtomically(candidate);
        this.currentConfig = candidate;
        RealWeather.LOGGER.info("Saved validated configuration to {}.", configPath);
    }

    private void writeConfigAtomically(WeatherConfig config) throws IOException {
        if (configPath.getParent() != null && !Files.exists(configPath.getParent())) {
            Files.createDirectories(configPath.getParent());
        }

        Path tempFile = configPath.resolveSibling(CONFIG_FILE_NAME + ".tmp");
        try (BufferedWriter writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
            GSON.toJson(config, writer);
        }

        try {
            Files.move(tempFile, configPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tempFile, configPath, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void backupCorruptedConfig() {
        try {
            if (Files.exists(configPath)) {
                Path backup = configPath.resolveSibling(CONFIG_FILE_NAME + ".corrupted." + Instant.now().toEpochMilli());
                Files.move(configPath, backup, StandardCopyOption.REPLACE_EXISTING);
                RealWeather.LOGGER.warn("Corrupted configuration backed up to {}.", backup);
            }
        } catch (IOException e) {
            RealWeather.LOGGER.error("Failed to backup corrupted config file: {}", e.getMessage());
        }
    }
}
