package com.example.bookunpatch;

import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class BookUnpatchPlugin extends JavaPlugin implements PluginMessageListener {

    private static final String CHANNEL = "bookdupe:dupe";

    @Override
    public void onEnable() {
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, this);
        patchConfig();
        patchReflection();
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this, CHANNEL);
    }

    private void patchConfig() {
        // Search common locations for paper-global.yml
        String[] locations = {
            "config/paper-global.yml",
            "paper-global.yml",
            "../config/paper-global.yml"
        };

        Path found = null;
        for (String loc : locations) {
            Path p = new File(loc).toPath().toAbsolutePath();
            getLogger().info("Checking: " + p);
            if (p.toFile().exists()) {
                found = p;
                getLogger().info("Found config at: " + p);
                break;
            }
        }

        if (found == null) {
            getLogger().warning("paper-global.yml not found in any location!");
            return;
        }

        try {
            List<String> lines = Files.readAllLines(found, StandardCharsets.UTF_8);
            boolean patched = false;
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains("update-equipment-on-player-actions")) {
                    getLogger().info("Found setting at line " + i + ": " + lines.get(i));
                    lines.set(i, "  update-equipment-on-player-actions: false");
                    patched = true;
                    break;
                }
            }
            if (patched) {
                Files.write(found, lines, StandardCharsets.UTF_8);
                getLogger().info("Successfully patched paper-global.yml! Restart server to apply.");
            } else {
                getLogger().warning("update-equipment-on-player-actions not found in config!");
            }
        } catch (IOException e) {
            getLogger().warning("IO error: " + e.getMessage());
        }
    }

    private void patchReflection() {
        try {
            Class<?> cls = Class.forName("io.papermc.paper.configuration.GlobalConfiguration");
            Object instance = cls.getMethod("get").invoke(null);

            // Print all fields in GlobalConfiguration to find the right one
            for (Field f : cls.getDeclaredFields()) {
                getLogger().info("GlobalConfig field: " + f.getName() + " type=" + f.getType().getSimpleName());
            }
            for (Field f : cls.getFields()) {
                getLogger().info("GlobalConfig public field: " + f.getName());
                if (f.getName().equals("misc") || f.getName().toLowerCase().contains("misc")) {
                    f.setAccessible(true);
                    Object misc = f.get(instance);
                    // Print all fields in Misc
                    for (Field mf : misc.getClass().getDeclaredFields()) {
                        getLogger().info("  Misc field: " + mf.getName() + " type=" + mf.getType().getSimpleName());
                        if (mf.getName().toLowerCase().contains("equipment") || mf.getName().toLowerCase().contains("update")) {
                            mf.setAccessible(true);
                            getLogger().info("  --> Found target field: " + mf.getName() + " = " + mf.get(misc));
                            mf.set(misc, false);
                            getLogger().info("  --> Set to false!");
                        }
                    }
                }
            }
        } catch (Exception e) {
            getLogger().warning("Reflection failed: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!channel.equals(CHANNEL)) return;

        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType().isAir()) continue;
            Item dropped = player.getWorld().dropItem(player.getLocation().add(0, 1.0, 0), stack.clone());
            Vector velocity = player.getLocation().getDirection().multiply(0.3).add(new Vector(0, 0.1, 0));
            dropped.setVelocity(velocity);
            dropped.setPickupDelay(40);
        }

        player.kickPlayer("");
    }
}
