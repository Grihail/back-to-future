package com.futureold.assets;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** The mod's Minecraft 26.4 files: objects straight from their files, the rest from the built pack, or all from a folder in development. */
@SideOnly(Side.CLIENT)
public final class RemotePack implements IResourcePack {

    private static final Set<String> DOMAINS = Collections
        .unmodifiableSet(new HashSet<>(java.util.Arrays.asList("minecraft", FutureOld.MOD_ID)));

    /** -Dfutureold.assets.dir: every file of the folder, or null. */
    private final File folder;
    private volatile Map<String, File> files = Collections.emptyMap();

    RemotePack(File folder) {
        this.folder = folder;
    }

    /** The files by their paths in the pack (assets/domain/...). */
    void setFiles(Map<String, File> files) {
        this.files = files;
    }

    private File file(ResourceLocation location) {
        String path = "assets/" + location.getResourceDomain() + "/" + location.getResourcePath();
        if (folder != null) {
            File f = new File(folder, path);
            return f.isFile() ? f : null;
        }
        return files.get(path);
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        File f = file(location);
        if (f == null) {
            throw new FileNotFoundException(location.toString());
        }
        return new BufferedInputStream(new FileInputStream(f));
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return file(location) != null;
    }

    @Override
    public Set<String> getResourceDomains() {
        return DOMAINS;
    }

    @Override
    public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        try (InputStream in = com.futureold.client.ModBranding.ownPackPng()) {
            return ImageIO.read(in);
        }
    }

    @Override
    public String getPackName() {
        return "Back to Future: Minecraft 26.4";
    }
}
