package cf.avicia.avomod2.client.configs;

public class ConfigToggle extends Config {
    public String[] choices;

    public ConfigToggle(String configsCategory, String sectionText, String defaultValue, String configsKey) {
        super(configsCategory, sectionText, defaultValue, configsKey);
        this.choices = new String[]{"Enabled", "Disabled"};
    }

    /** A setting that cycles through its own choices instead of Enabled/Disabled. */
    public ConfigToggle(String configsCategory, String sectionText, String defaultValue, String configsKey, String... choices) {
        super(configsCategory, sectionText, defaultValue, configsKey);
        this.choices = choices;
    }
}
