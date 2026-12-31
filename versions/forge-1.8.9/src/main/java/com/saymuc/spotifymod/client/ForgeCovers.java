package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.awt.image.BufferedImage;
import java.util.concurrent.TimeUnit;

/** Limit legacy GPU cache to 32 covers (~18MiB worst-case RGBA). */
final class ForgeCovers {
    private static final CoverCache<String,ResourceLocation> CACHE=new CoverCache<>(32,
        TimeUnit.SECONDS.toNanos(30),System::nanoTime,id->Minecraft.getMinecraft().getTextureManager().deleteTexture(id));
    static boolean has(String key){return CACHE.has(key);}
    static void retry(String key){CACHE.retry(key);}
    static ResourceLocation get(String key){return CACHE.get(key);}
    static void put(String key,byte[] bytes){
        if(bytes==null||bytes.length==0){CACHE.failed(key);return;}
        try{
            BufferedImage image=ImageIO.read(new ByteArrayInputStream(bytes));
            if(image==null){CACHE.failed(key);return;}
            ResourceLocation id=Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("spotify_cover",new DynamicTexture(image));
            CACHE.put(key,id);
        }catch(Exception e){CACHE.failed(key);CoreLog.LOGGER.warn("Could not register cover texture",e);}
    }
    static void clear(){CACHE.clear();}
    private ForgeCovers(){}
}
