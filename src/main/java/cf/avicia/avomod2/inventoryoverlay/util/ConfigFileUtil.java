package cf.avicia.avomod2.inventoryoverlay.util;

import net.minecraft.client.MinecraftClient;

import java.io.*;

public class ConfigFileUtil {

    private static File getConfigFile(String fileName) {
        return new File(new File(MinecraftClient.getInstance().runDirectory, "config"), fileName);
    }

    /** Last modification time in ms, or 0 if the file doesn't exist. */
    public static long lastModified(String fileName) {
        return getConfigFile(fileName).lastModified();
    }

    /** Marks the file as fresh without rewriting it. */
    public static void touch(String fileName) {
        File file = getConfigFile(fileName);
        if (file.exists() && !file.setLastModified(System.currentTimeMillis())) {
            System.err.println("Could not update modification time of " + file);
        }
    }

    public static void writeFile(String fileName, String content) {
        File configDirectory = new File(MinecraftClient.getInstance().runDirectory, "config");

        if (!configDirectory.exists()) {
            if (!configDirectory.mkdirs()) {
                return;
            }
        }

        File fileToWrite = new File(configDirectory, fileName);

        try (FileWriter writer = new FileWriter(fileToWrite)) {
            writer.write(content);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static String readFile(String fileName) {
        File configDirectory = new File(MinecraftClient.getInstance().runDirectory, "config");

        File fileToRead = new File(configDirectory, fileName);

        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(fileToRead))) {
            String line;
            while ((line = reader.readLine()) != null) {
                content.append(line).append(System.lineSeparator());
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        return content.toString();
    }
}
