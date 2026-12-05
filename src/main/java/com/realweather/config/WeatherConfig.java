package com.realweather.config;

import java.util.Objects;

public class WeatherConfig {
    private boolean enabled = true;
    private String weatherProvider = "open-meteo";
    private String locationName = "London, United Kingdom";
    private double latitude = 51.5074;
    private double longitude = -0.1278;
    private int updateIntervalMinutes = 15;
    private boolean syncRain = true;
    private boolean syncThunder = true;
    private boolean syncSnow = true;

    private int apiTimeoutSeconds = 10;
    private int retryIntervalSeconds = 60;
    private int cacheDurationMinutes = 30;
    private boolean debugLogging = false;

    public WeatherConfig() {
    }

    public WeatherConfig copy() {
        WeatherConfig copy = new WeatherConfig();
        copy.enabled = this.enabled;
        copy.weatherProvider = this.weatherProvider;
        copy.locationName = this.locationName;
        copy.latitude = this.latitude;
        copy.longitude = this.longitude;
        copy.updateIntervalMinutes = this.updateIntervalMinutes;
        copy.syncRain = this.syncRain;
        copy.syncThunder = this.syncThunder;
        copy.syncSnow = this.syncSnow;
        copy.apiTimeoutSeconds = this.apiTimeoutSeconds;
        copy.retryIntervalSeconds = this.retryIntervalSeconds;
        copy.cacheDurationMinutes = this.cacheDurationMinutes;
        copy.debugLogging = this.debugLogging;
        return copy;
    }

    public static boolean isValidLatitude(double latitude) {
        return !Double.isNaN(latitude) && !Double.isInfinite(latitude) && latitude >= -90.0 && latitude <= 90.0;
    }

    public static boolean isValidLongitude(double longitude) {
        return !Double.isNaN(longitude) && !Double.isInfinite(longitude) && longitude >= -180.0 && longitude <= 180.0;
    }

    public static double parseLatitude(String input) {
        if (input == null || input.trim().isEmpty()) {
            throw new IllegalArgumentException("Latitude cannot be empty.");
        }
        double value;
        try {
            value = Double.parseDouble(input.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Latitude must be a valid number.");
        }
        if (!isValidLatitude(value)) {
            throw new IllegalArgumentException("Latitude must be a finite number between -90 and 90.");
        }
        return value;
    }

    public static double parseLongitude(String input) {
        if (input == null || input.trim().isEmpty()) {
            throw new IllegalArgumentException("Longitude cannot be empty.");
        }
        double value;
        try {
            value = Double.parseDouble(input.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Longitude must be a valid number.");
        }
        if (!isValidLongitude(value)) {
            throw new IllegalArgumentException("Longitude must be a finite number between -180 and 180.");
        }
        return value;
    }

    public static int parseUpdateIntervalMinutes(String input) {
        if (input == null || input.trim().isEmpty()) {
            throw new IllegalArgumentException("Update interval cannot be empty.");
        }
        int value;
        try {
            value = Integer.parseInt(input.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Update interval must be a whole number.");
        }
        if (value < 1) {
            throw new IllegalArgumentException("Update interval must be at least 1 minute.");
        }
        return value;
    }

    public void validateStrict() {
        if (locationName == null || locationName.isBlank()) {
            throw new IllegalArgumentException("Location name cannot be empty.");
        }
        if (weatherProvider == null || weatherProvider.isBlank()) {
            throw new IllegalArgumentException("Weather provider cannot be empty.");
        }
        if (!isValidLatitude(latitude)) {
            throw new IllegalArgumentException("Latitude must be a finite number between -90 and 90.");
        }
        if (!isValidLongitude(longitude)) {
            throw new IllegalArgumentException("Longitude must be a finite number between -180 and 180.");
        }
        if (updateIntervalMinutes < 1) {
            throw new IllegalArgumentException("Update interval must be at least 1 minute.");
        }
        if (apiTimeoutSeconds < 1) {
            throw new IllegalArgumentException("API timeout must be at least 1 second.");
        }
        if (retryIntervalSeconds < 5) {
            throw new IllegalArgumentException("Retry interval must be at least 5 seconds.");
        }
        if (cacheDurationMinutes < 1) {
            throw new IllegalArgumentException("Cache duration must be at least 1 minute.");
        }
    }

    public void validate() {
        if (locationName == null || locationName.isBlank()) {
            locationName = "Default Location";
        }
        if (weatherProvider == null || weatherProvider.isBlank()) {
            weatherProvider = "open-meteo";
        }
        if (Double.isNaN(latitude) || Double.isInfinite(latitude) || latitude < -90.0 || latitude > 90.0) {
            latitude = (Double.isNaN(latitude) || Double.isInfinite(latitude)) ? 0.0 : Math.max(-90.0, Math.min(90.0, latitude));
        }
        if (Double.isNaN(longitude) || Double.isInfinite(longitude) || longitude < -180.0 || longitude > 180.0) {
            longitude = (Double.isNaN(longitude) || Double.isInfinite(longitude)) ? 0.0 : Math.max(-180.0, Math.min(180.0, longitude));
        }
        if (updateIntervalMinutes < 1) {
            updateIntervalMinutes = 15;
        }
        if (apiTimeoutSeconds < 1) {
            apiTimeoutSeconds = 10;
        }
        if (retryIntervalSeconds < 5) {
            retryIntervalSeconds = 60;
        }
        if (cacheDurationMinutes < 1) {
            cacheDurationMinutes = 30;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getWeatherProvider() {
        return weatherProvider;
    }

    public void setWeatherProvider(String weatherProvider) {
        this.weatherProvider = weatherProvider;
    }

    public String getLocationName() {
        return locationName;
    }

    public void setLocationName(String locationName) {
        this.locationName = locationName;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public int getUpdateIntervalMinutes() {
        return updateIntervalMinutes;
    }

    public void setUpdateIntervalMinutes(int updateIntervalMinutes) {
        this.updateIntervalMinutes = updateIntervalMinutes;
    }

    public boolean isSyncRain() {
        return syncRain;
    }

    public void setSyncRain(boolean syncRain) {
        this.syncRain = syncRain;
    }

    public boolean isSyncThunder() {
        return syncThunder;
    }

    public void setSyncThunder(boolean syncThunder) {
        this.syncThunder = syncThunder;
    }

    public boolean isSyncSnow() {
        return syncSnow;
    }

    public void setSyncSnow(boolean syncSnow) {
        this.syncSnow = syncSnow;
    }

    public int getApiTimeoutSeconds() {
        return apiTimeoutSeconds;
    }

    public void setApiTimeoutSeconds(int apiTimeoutSeconds) {
        this.apiTimeoutSeconds = apiTimeoutSeconds;
    }

    public int getRetryIntervalSeconds() {
        return retryIntervalSeconds;
    }

    public void setRetryIntervalSeconds(int retryIntervalSeconds) {
        this.retryIntervalSeconds = retryIntervalSeconds;
    }

    public int getCacheDurationMinutes() {
        return cacheDurationMinutes;
    }

    public void setCacheDurationMinutes(int cacheDurationMinutes) {
        this.cacheDurationMinutes = cacheDurationMinutes;
    }

    public boolean isDebugLogging() {
        return debugLogging;
    }

    public void setDebugLogging(boolean debugLogging) {
        this.debugLogging = debugLogging;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WeatherConfig that)) return false;
        return enabled == that.enabled &&
                Double.compare(that.latitude, latitude) == 0 &&
                Double.compare(that.longitude, longitude) == 0 &&
                updateIntervalMinutes == that.updateIntervalMinutes &&
                syncRain == that.syncRain &&
                syncThunder == that.syncThunder &&
                syncSnow == that.syncSnow &&
                apiTimeoutSeconds == that.apiTimeoutSeconds &&
                retryIntervalSeconds == that.retryIntervalSeconds &&
                cacheDurationMinutes == that.cacheDurationMinutes &&
                debugLogging == that.debugLogging &&
                Objects.equals(weatherProvider, that.weatherProvider) &&
                Objects.equals(locationName, that.locationName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(enabled, weatherProvider, locationName, latitude, longitude,
                updateIntervalMinutes, syncRain, syncThunder, syncSnow,
                apiTimeoutSeconds, retryIntervalSeconds, cacheDurationMinutes, debugLogging);
    }
}
