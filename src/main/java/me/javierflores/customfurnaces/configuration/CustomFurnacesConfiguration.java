package me.javierflores.customfurnaces.configuration;

import de.bsommerfeld.jshepherd.annotation.Comment;
import de.bsommerfeld.jshepherd.annotation.Key;
import de.bsommerfeld.jshepherd.core.ConfigurablePojo;

@Comment("Custom Furnaces configuration")
public final class CustomFurnacesConfiguration extends ConfigurablePojo<CustomFurnacesConfiguration> {

    @Key("resource-pack-url")
    @Comment("URL from which clients can download the Custom Furnaces resource pack.")
    private String resourcePackUrl = "";

    @Key("dev-mode")
    @Comment("Serves the embedded resource pack from the Minecraft server port. Development use only.")
    private boolean devMode;

    public String resourcePackUrl() {
        return this.resourcePackUrl;
    }

    public boolean devMode() {
        return this.devMode;
    }
}
