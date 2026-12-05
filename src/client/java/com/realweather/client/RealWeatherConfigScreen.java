package com.realweather.client;

import com.realweather.RealWeather;
import com.realweather.config.ConfigManager;
import com.realweather.config.WeatherConfig;
import com.realweather.location.GeocodingProvider;
import com.realweather.location.LocationData;
import com.realweather.location.OpenMeteoGeocodingProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.layouts.SpacerElement;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletionException;

public class RealWeatherConfigScreen extends Screen {
    private static final int CONTENT_WIDTH = 310;
    private static final int MAX_SEARCH_RESULTS = 5;

    public enum LocationMode {
        SEARCH("Place Search"),
        MANUAL("Manual Coordinates");

        private final String label;

        LocationMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final Screen parent;
    private final ConfigManager configManager;
    private final GeocodingProvider geocodingProvider;

    private HeaderAndFooterLayout layout;
    private ScrollableLayout scrollableLayout;

    private LocationMode locationMode = LocationMode.SEARCH;
    private String searchQuery = "";
    private String manualLocationName;
    private String manualLatitudeText;
    private String manualLongitudeText;
    private String resolvedLocationName = "";
    private String resolvedLatitudeText = "";
    private String resolvedLongitudeText = "";
    private boolean enabledValue;
    private String updateIntervalText;
    private boolean syncRainValue;
    private boolean syncThunderValue;
    private boolean syncSnowValue;

    private List<LocationData> searchResults = List.of();
    private int selectedLocationIndex = -1;
    private boolean searching = false;
    private long searchGeneration = 0;
    private boolean savedSuccessfully = false;
    private Component statusMessage = Component.empty();

    private EditBox searchBox;
    private Button searchButton;
    private EditBox locationNameBox;
    private EditBox latitudeBox;
    private EditBox longitudeBox;
    private EditBox updateIntervalBox;
    private StringWidget statusWidget;
    private Button closeButton;

    public RealWeatherConfigScreen(Screen parent) {
        this(parent,
                RealWeather.getInstance().getConfigManager(),
                new OpenMeteoGeocodingProvider());
    }

    public RealWeatherConfigScreen(Screen parent, ConfigManager configManager, GeocodingProvider geocodingProvider) {
        super(Component.literal("RealWeather Configuration"));
        this.parent = parent;
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.geocodingProvider = Objects.requireNonNull(geocodingProvider, "geocodingProvider cannot be null");
        loadFromConfig(this.configManager.getConfig());
    }

    private void loadFromConfig(WeatherConfig config) {
        this.manualLocationName = config.getLocationName();
        this.manualLatitudeText = formatCoordinate(config.getLatitude());
        this.manualLongitudeText = formatCoordinate(config.getLongitude());
        this.resolvedLocationName = "";
        this.resolvedLatitudeText = "";
        this.resolvedLongitudeText = "";
        this.enabledValue = config.isEnabled();
        this.updateIntervalText = Integer.toString(config.getUpdateIntervalMinutes());
        this.syncRainValue = config.isSyncRain();
        this.syncThunderValue = config.isSyncThunder();
        this.syncSnowValue = config.isSyncSnow();
    }

    @Override
    protected void init() {
        this.layout = new HeaderAndFooterLayout(this, 32, 48);
        this.layout.addTitleHeader(this.title, this.font);

        LinearLayout body = LinearLayout.vertical().spacing(6);
        body.addChild(SpacerElement.height(4));

        if (isConnectedToRemoteServer()) {
            StringWidget remoteNotice = new StringWidget(
                    CONTENT_WIDTH,
                    12,
                    Component.literal("Remote server: changes only apply to local/singleplayer config.")
                            .withStyle(ChatFormatting.YELLOW),
                    this.font
            ).setMaxWidth(CONTENT_WIDTH, StringWidget.TextOverflow.CLAMPED);
            body.addChild(remoteNotice);
        }

        // --- Location Section ---
        body.addChild(sectionHeader("Location"));

        CycleButton<LocationMode> modeToggle = CycleButton
                .<LocationMode>builder(mode -> Component.literal(mode.getLabel()), this.locationMode)
                .withValues(LocationMode.values())
                .create(0, 0, CONTENT_WIDTH, 20, Component.literal("Location Method"), (btn, mode) -> {
                    this.locationMode = mode;
                    this.savedSuccessfully = false;
                    this.statusMessage = Component.empty();
                    this.rebuildWidgets();
                });
        body.addChild(modeToggle);

        if (this.locationMode == LocationMode.SEARCH) {
            LinearLayout searchRow = LinearLayout.horizontal().spacing(4);
            this.searchBox = new EditBox(this.font, 0, 0, 226, 20, Component.literal("Search Place"));
            this.searchBox.setMaxLength(128);
            this.searchBox.setValue(this.searchQuery);
            this.searchBox.setHint(Component.literal("e.g. London, Tokyo, Canada"));
            this.searchBox.setResponder(val -> this.searchQuery = val);
            searchRow.addChild(this.searchBox);

            this.searchButton = Button.builder(
                    Component.literal(this.searching ? "Searching..." : "Search"),
                    btn -> triggerPlaceSearch()
            ).bounds(0, 0, 80, 20).build();
            this.searchButton.active = !this.searching;
            searchRow.addChild(this.searchButton);
            body.addChild(searchRow);

            if (!this.searchResults.isEmpty()) {
                body.addChild(new StringWidget(
                        CONTENT_WIDTH,
                        12,
                        Component.literal("Matching Locations (" + this.searchResults.size() + "):")
                                .withStyle(ChatFormatting.GRAY),
                        this.font
                ));
                for (int i = 0; i < this.searchResults.size(); i++) {
                    final int idx = i;
                    LocationData loc = this.searchResults.get(i);
                    boolean selected = idx == this.selectedLocationIndex;
                    String prefix = selected ? "> " : "";
                    String label = String.format("%s%s (%s, %s)",
                            prefix,
                            loc.getDisplayName(),
                            formatCoordinate(loc.latitude()),
                            formatCoordinate(loc.longitude()));
                    Button resultBtn = Button.builder(Component.literal(label), btn -> selectSearchResult(idx))
                            .bounds(0, 0, CONTENT_WIDTH, 20)
                            .tooltip(Tooltip.create(Component.literal(label)))
                            .build();
                    resultBtn.active = !selected;
                    body.addChild(resultBtn);
                }
            }
        } else {
            this.searchBox = null;
            this.searchButton = null;
        }

        boolean manualEditable = this.locationMode == LocationMode.MANUAL;

        body.addChild(fieldLabel(manualEditable ? "Location Name" : "Resolved Location Name"));
        this.locationNameBox = new EditBox(this.font, 0, 0, CONTENT_WIDTH, 20, Component.literal("Location Name"));
        this.locationNameBox.setMaxLength(128);
        this.locationNameBox.setValue(manualEditable ? this.manualLocationName : this.resolvedLocationName);
        this.locationNameBox.setEditable(manualEditable);
        if (!manualEditable) {
            this.locationNameBox.setHint(Component.literal("Select a search result above"));
        }
        this.locationNameBox.setResponder(val -> {
            if (manualEditable) {
                this.manualLocationName = val;
            }
            this.savedSuccessfully = false;
        });
        body.addChild(this.locationNameBox);

        LinearLayout coordsLabelRow = LinearLayout.horizontal().spacing(8);
        coordsLabelRow.addChild(new StringWidget(151, 12,
                Component.literal("Latitude (-90 to 90)").withStyle(ChatFormatting.GRAY), this.font));
        coordsLabelRow.addChild(new StringWidget(151, 12,
                Component.literal("Longitude (-180 to 180)").withStyle(ChatFormatting.GRAY), this.font));
        body.addChild(coordsLabelRow);

        LinearLayout coordsInputRow = LinearLayout.horizontal().spacing(8);
        this.latitudeBox = new EditBox(this.font, 0, 0, 151, 20, Component.literal("Latitude"));
        this.latitudeBox.setMaxLength(32);
        this.latitudeBox.setValue(manualEditable ? this.manualLatitudeText : this.resolvedLatitudeText);
        this.latitudeBox.setEditable(manualEditable);
        this.latitudeBox.setResponder(val -> {
            if (manualEditable) {
                this.manualLatitudeText = val;
            }
            this.savedSuccessfully = false;
        });
        coordsInputRow.addChild(this.latitudeBox);

        this.longitudeBox = new EditBox(this.font, 0, 0, 151, 20, Component.literal("Longitude"));
        this.longitudeBox.setMaxLength(32);
        this.longitudeBox.setValue(manualEditable ? this.manualLongitudeText : this.resolvedLongitudeText);
        this.longitudeBox.setEditable(manualEditable);
        this.longitudeBox.setResponder(val -> {
            if (manualEditable) {
                this.manualLongitudeText = val;
            }
            this.savedSuccessfully = false;
        });
        coordsInputRow.addChild(this.longitudeBox);
        body.addChild(coordsInputRow);

        // --- Synchronization Section ---
        body.addChild(sectionHeader("Synchronization"));

        LinearLayout syncTopRow = LinearLayout.horizontal().spacing(8);
        CycleButton<Boolean> enabledButton = CycleButton.onOffBuilder(this.enabledValue)
                .create(0, 0, 151, 20, Component.literal("RealWeather"), (btn, val) -> {
                    this.enabledValue = val;
                    this.savedSuccessfully = false;
                });
        syncTopRow.addChild(enabledButton);

        CycleButton<Boolean> syncRainButton = CycleButton.onOffBuilder(this.syncRainValue)
                .create(0, 0, 151, 20, Component.literal("Sync Rain"), (btn, val) -> {
                    this.syncRainValue = val;
                    this.savedSuccessfully = false;
                });
        syncTopRow.addChild(syncRainButton);
        body.addChild(syncTopRow);

        LinearLayout syncMidRow = LinearLayout.horizontal().spacing(8);
        CycleButton<Boolean> syncThunderButton = CycleButton.onOffBuilder(this.syncThunderValue)
                .create(0, 0, 151, 20, Component.literal("Sync Thunder"), (btn, val) -> {
                    this.syncThunderValue = val;
                    this.savedSuccessfully = false;
                });
        syncMidRow.addChild(syncThunderButton);

        CycleButton<Boolean> syncSnowButton = CycleButton.onOffBuilder(this.syncSnowValue)
                .create(0, 0, 151, 20, Component.literal("Sync Snow"), (btn, val) -> {
                    this.syncSnowValue = val;
                    this.savedSuccessfully = false;
                });
        syncMidRow.addChild(syncSnowButton);
        body.addChild(syncMidRow);

        body.addChild(fieldLabel("Update Interval (minutes, >= 1)"));
        this.updateIntervalBox = new EditBox(this.font, 0, 0, CONTENT_WIDTH, 20, Component.literal("Update Interval"));
        this.updateIntervalBox.setMaxLength(10);
        this.updateIntervalBox.setValue(this.updateIntervalText);
        this.updateIntervalBox.setResponder(val -> {
            this.updateIntervalText = val;
            this.savedSuccessfully = false;
        });
        body.addChild(this.updateIntervalBox);
        body.addChild(SpacerElement.height(4));

        body.arrangeElements();
        this.scrollableLayout = new ScrollableLayout(this.minecraft, body, Math.max(1, this.layout.getContentHeight()));
        this.layout.addToContents(this.scrollableLayout);

        // --- Footer (Status feedback + Save / Cancel) ---
        LinearLayout footerLayout = LinearLayout.vertical().spacing(4);
        this.statusWidget = new StringWidget(CONTENT_WIDTH, 12, this.statusMessage, this.font)
                .setMaxWidth(CONTENT_WIDTH, StringWidget.TextOverflow.CLAMPED);
        footerLayout.addChild(this.statusWidget, LayoutSettings::alignHorizontallyCenter);

        LinearLayout buttonRow = LinearLayout.horizontal().spacing(8);
        Button saveButton = Button.builder(Component.literal("Save"), btn -> onSave())
                .bounds(0, 0, 151, 20)
                .build();
        Component closeLabel = this.savedSuccessfully ? CommonComponents.GUI_DONE : CommonComponents.GUI_CANCEL;
        this.closeButton = Button.builder(closeLabel, btn -> onClose())
                .bounds(0, 0, 151, 20)
                .build();
        buttonRow.addChild(saveButton);
        buttonRow.addChild(this.closeButton);
        footerLayout.addChild(buttonRow, LayoutSettings::alignHorizontallyCenter);

        this.layout.addToFooter(footerLayout);
        this.layout.visitWidgets(this::addRenderableWidget);
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        if (this.layout != null) {
            this.layout.arrangeElements();
            if (this.scrollableLayout != null) {
                this.scrollableLayout.setMaxHeight(Math.max(1, this.layout.getContentHeight()));
                this.layout.arrangeElements();
            }
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)
                && this.searchBox != null && this.searchBox.isFocused()) {
            triggerPlaceSearch();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    private void triggerPlaceSearch() {
        String query = this.searchQuery != null ? this.searchQuery.trim() : "";
        if (query.isEmpty()) {
            setStatus(Component.literal("Enter a place name before searching.").withStyle(ChatFormatting.RED));
            return;
        }

        final long gen = ++this.searchGeneration;
        this.searching = true;
        this.savedSuccessfully = false;
        this.selectedLocationIndex = -1;
        this.searchResults = List.of();
        if (this.searchButton != null) {
            this.searchButton.active = false;
            this.searchButton.setMessage(Component.literal("Searching..."));
        }
        setStatus(Component.literal("Searching Open-Meteo for \"" + query + "\"...").withStyle(ChatFormatting.YELLOW));

        this.geocodingProvider.search(query, MAX_SEARCH_RESULTS)
                .whenComplete((results, error) -> {
                    if (this.minecraft == null) {
                        return;
                    }
                    this.minecraft.execute(() -> {
                        if (gen != this.searchGeneration || this.minecraft.gui.screen() != this) {
                            return;
                        }
                        this.searching = false;

                        if (error != null) {
                            Throwable cause = error instanceof CompletionException && error.getCause() != null
                                    ? error.getCause() : error;
                            RealWeather.LOGGER.warn("Geocoding search failed for '{}': {}", query, cause.getMessage());
                            this.searchResults = List.of();
                            this.statusMessage = Component.literal("Search failed: " + describeError(cause))
                                    .withStyle(ChatFormatting.RED);
                            this.rebuildWidgets();
                            return;
                        }

                        if (results == null || results.isEmpty()) {
                            this.searchResults = List.of();
                            this.statusMessage = Component.literal("No locations found for \"" + query + "\".")
                                    .withStyle(ChatFormatting.YELLOW);
                            this.rebuildWidgets();
                            return;
                        }

                        this.searchResults = results;
                        this.statusMessage = Component.literal("Found " + results.size() + " result(s). Select one below.")
                                .withStyle(ChatFormatting.AQUA);
                        this.rebuildWidgets();
                    });
                });
    }

    private void selectSearchResult(int index) {
        if (index < 0 || index >= this.searchResults.size()) {
            return;
        }
        LocationData chosen = this.searchResults.get(index);
        this.selectedLocationIndex = index;
        this.resolvedLocationName = chosen.getDisplayName();
        this.resolvedLatitudeText = formatCoordinate(chosen.latitude());
        this.resolvedLongitudeText = formatCoordinate(chosen.longitude());
        this.manualLocationName = this.resolvedLocationName;
        this.manualLatitudeText = this.resolvedLatitudeText;
        this.manualLongitudeText = this.resolvedLongitudeText;
        this.savedSuccessfully = false;
        this.statusMessage = Component.literal("Selected: " + chosen.getDisplayName() + ". Click Save to apply.")
                .withStyle(ChatFormatting.GREEN);
        this.rebuildWidgets();
    }

    private void onSave() {
        try {
            WeatherConfig existing = this.configManager.getConfig();
            String finalName;
            double lat;
            double lon;

            if (this.locationMode == LocationMode.MANUAL) {
                if (this.manualLocationName == null || this.manualLocationName.isBlank()) {
                    throw new IllegalArgumentException("Location name cannot be empty.");
                }
                finalName = this.manualLocationName.trim();
                lat = WeatherConfig.parseLatitude(this.manualLatitudeText);
                lon = WeatherConfig.parseLongitude(this.manualLongitudeText);
            } else if (!this.resolvedLocationName.isBlank()
                    || !this.resolvedLatitudeText.isBlank()
                    || !this.resolvedLongitudeText.isBlank()) {
                if (this.resolvedLocationName.isBlank()) {
                    throw new IllegalArgumentException("Location name cannot be empty.");
                }
                finalName = this.resolvedLocationName.trim();
                lat = WeatherConfig.parseLatitude(this.resolvedLatitudeText);
                lon = WeatherConfig.parseLongitude(this.resolvedLongitudeText);
            } else {
                // No new search result selected in Search mode; keep existing saved location
                finalName = existing.getLocationName();
                lat = existing.getLatitude();
                lon = existing.getLongitude();
            }

            int interval = WeatherConfig.parseUpdateIntervalMinutes(this.updateIntervalText);

            WeatherConfig candidate = existing.copy();
            candidate.setLocationName(finalName);
            candidate.setLatitude(lat);
            candidate.setLongitude(lon);
            candidate.setEnabled(this.enabledValue);
            candidate.setUpdateIntervalMinutes(interval);
            candidate.setSyncRain(this.syncRainValue);
            candidate.setSyncThunder(this.syncThunderValue);
            candidate.setSyncSnow(this.syncSnowValue);

            RealWeather mod = RealWeather.getInstance();
            if (mod != null && mod.getConfigManager() == this.configManager) {
                mod.applyUpdatedConfig(candidate);
            } else {
                this.configManager.saveValidatedConfig(candidate);
            }

            this.manualLocationName = candidate.getLocationName();
            this.manualLatitudeText = formatCoordinate(candidate.getLatitude());
            this.manualLongitudeText = formatCoordinate(candidate.getLongitude());

            this.savedSuccessfully = true;
            setStatus(Component.literal("Configuration saved.").withStyle(ChatFormatting.GREEN));
            if (this.closeButton != null) {
                this.closeButton.setMessage(CommonComponents.GUI_DONE);
            }
        } catch (Exception e) {
            this.savedSuccessfully = false;
            setStatus(Component.literal(e.getMessage() != null ? e.getMessage() : "Invalid configuration.")
                    .withStyle(ChatFormatting.RED));
        }
    }

    private void setStatus(Component message) {
        this.statusMessage = message;
        if (this.statusWidget != null) {
            this.statusWidget.setMessage(message);
        }
    }

    private StringWidget sectionHeader(String text) {
        return new StringWidget(
                CONTENT_WIDTH,
                14,
                Component.literal(text).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                this.font
        );
    }

    private StringWidget fieldLabel(String text) {
        return new StringWidget(
                CONTENT_WIDTH,
                12,
                Component.literal(text).withStyle(ChatFormatting.GRAY),
                this.font
        );
    }

    private boolean isConnectedToRemoteServer() {
        return this.minecraft != null && this.minecraft.level != null && !this.minecraft.hasSingleplayerServer();
    }

    private static String formatCoordinate(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static String describeError(Throwable cause) {
        if (cause == null || cause.getMessage() == null || cause.getMessage().isBlank()) {
            return cause != null ? cause.getClass().getSimpleName() : "Unknown error";
        }
        return cause.getMessage();
    }
}
