package com.maixr.entropytech.content.entropy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;

/**
 * 全部熵键的登记处。
 *
 * <p>每个 {@link EntropyVariant} 对应<b>唯一一个</b> {@link EntropyKey} 实例
 * （key 本身只描述「是哪种熵」，数量由 AE2 的堆叠结构携带，和 AEItemKey 一样）。
 * 因为实例是唯一的，{@code ==} 比较就能成立，序列化时可以按 id 反查回同一个实例。
 */
public final class EntropyKeys {

    private static final Map<ResourceLocation, EntropyKey> BY_ID;
    private static final List<EntropyKey> ALL;

    static {
        Map<ResourceLocation, EntropyKey> map = new LinkedHashMap<>();
        for (EntropyVariant variant : EntropyVariant.values()) {
            EntropyKey key = new EntropyKey(variant);
            map.put(key.getId(), key);
        }
        BY_ID = Collections.unmodifiableMap(map);
        ALL = Collections.unmodifiableList(new ArrayList<>(map.values()));
    }

    private EntropyKeys() {
    }

    /** 全部变体，顺序与 {@link EntropyVariant} 一致。 */
    public static List<EntropyKey> all() {
        return ALL;
    }

    public static EntropyKey of(EntropyVariant variant) {
        return BY_ID.get(variant.keyId());
    }

    /** 按注册 id 反查；未知 id 会抛异常（存档里出现未知熵时便于第一时间发现）。 */
    public static EntropyKey byId(ResourceLocation id) {
        EntropyKey key = BY_ID.get(id);
        if (key == null) {
            throw new IllegalArgumentException("Unknown entropy variant: " + id);
        }
        return key;
    }

    public static boolean exists(ResourceLocation id) {
        return BY_ID.containsKey(id);
    }
}
