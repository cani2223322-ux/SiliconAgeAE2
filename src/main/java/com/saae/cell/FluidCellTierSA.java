package com.saae.cell;

/**
 * Six tiers of Silicon Age ME Fluid Storage Cells:
 * 0..3 multi-type cells (256K / 1M / 4M / 16M) and 4..5 single-type mono cells (MONO 16K / MONO 1M).
 */
public enum FluidCellTierSA {
    T256K(0, "256k", 16, 1024L * 1000L, 0.5D, false),
    T1M(1, "1m", 32, 4096L * 1000L, 1.0D, false),
    T4M(2, "4m", 48, 16384L * 1000L, 2.0D, false),
    T16M(3, "16m", 63, 131072L * 1000L, 4.0D, false),
    MONO_16K(4, "mono16k", 1, 16384L * 1000L, 1.5D, true),
    MONO_1M(5, "mono1m", 1, 1000000L * 1000L, 5.0D, true);

    public static final FluidCellTierSA[] VALUES = values();

    public final int meta;
    public final String key;
    public final int maxTypes;
    public final long capacityMb;
    public final double idleDrain;
    public final boolean mono;

    FluidCellTierSA(int meta, String key, int maxTypes, long capacityMb, double idleDrain, boolean mono) {
        this.meta = meta;
        this.key = key;
        this.maxTypes = maxTypes;
        this.capacityMb = capacityMb;
        this.idleDrain = idleDrain;
        this.mono = mono;
    }

    public long capacityBuckets() {
        return capacityMb / 1000L;
    }

    public static FluidCellTierSA byMeta(int meta) {
        if (meta < 0 || meta >= VALUES.length) {
            return T256K;
        }
        return VALUES[meta];
    }
}
