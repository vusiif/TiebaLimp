package com.huanchengfly.tieba.post.utils;

import android.content.Context;
import android.util.Base64;

import androidx.annotation.Nullable;

import com.google.gson.JsonSyntaxException;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class CacheUtil {
    private CacheUtil() {
    }

    @Nullable
    public static <T> T getCache(Context context, String cacheId, Class<T> tClass) {
        if (context == null || cacheId == null || tClass == null) {
            return null;
        }
        File cacheDir = context.getExternalCacheDir();
        if (cacheDir == null) {
            cacheDir = context.getCacheDir();
        }
        if (cacheDir == null) {
            return null;
        }
        String fileName = MD5Util.toMd5(tClass.getName() + "_" + cacheId);
        if (fileName == null) {
            return null;
        }
        File cacheFile = new File(cacheDir, fileName);
        if (cacheFile.exists()) {
            try {
                String raw = FileUtil.readFile(cacheFile);
                if (raw == null || raw.isEmpty()) {
                    return null;
                }
                return GsonUtil.getGson().fromJson(base64Decode(raw), tClass);
            } catch (JsonSyntaxException | IllegalArgumentException e) {
                e.printStackTrace();
                //noinspection ResultOfMethodCallIgnored
                cacheFile.delete();
            }
        }
        return null;
    }

    public static void putCache(Context context, String cacheId, Object object) {
        if (context == null || cacheId == null || object == null) {
            return;
        }
        File cacheDir = context.getExternalCacheDir();
        if (cacheDir == null) {
            cacheDir = context.getCacheDir();
        }
        if (cacheDir == null) {
            return;
        }
        String fileName = MD5Util.toMd5(object.getClass().getName() + "_" + cacheId);
        if (fileName == null) {
            return;
        }
        File cacheFile = new File(cacheDir, fileName);
        try {
            if (cacheFile.exists() || cacheFile.createNewFile()) {
                try {
                    FileUtil.writeFile(cacheFile, base64Encode(GsonUtil.getGson().toJson(object)), false);
                } catch (JsonSyntaxException e) {
                    e.printStackTrace();
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static String base64Encode(String s) {
        if (s == null) {
            return "";
        }
        return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.DEFAULT);
    }

    public static String base64Decode(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        return new String(Base64.decode(s.getBytes(StandardCharsets.UTF_8), Base64.DEFAULT), StandardCharsets.UTF_8);
    }
}
