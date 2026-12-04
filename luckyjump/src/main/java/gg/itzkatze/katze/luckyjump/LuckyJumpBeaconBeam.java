package gg.itzkatze.katze.luckyjump;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class LuckyJumpBeaconBeam {
    private BlockDisplay display;
    private Material color;

    void show(Location origin, Material beamColor) {
        if (display == null || !display.isValid()) {
            float height = origin.getWorld().getMaxHeight() - origin.getBlockY();
            display = origin.getWorld().spawn(origin, BlockDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setBrightness(new Display.Brightness(15, 15));
                entity.setViewRange(4);
                entity.setDisplayWidth(1);
                entity.setDisplayHeight(height);
                entity.setTransformation(new Transformation(new Vector3f(-0.15f, 0, -0.15f), new Quaternionf(),
                        new Vector3f(0.3f, height, 0.3f), new Quaternionf()));
                entity.setBlock(Bukkit.createBlockData(beamColor));
            });
        } else if (beamColor != color) {
            display.setBlock(Bukkit.createBlockData(beamColor));
        }
        color = beamColor;
    }

    void remove() {
        if (display != null) display.remove();
        display = null;
        color = null;
    }
}
