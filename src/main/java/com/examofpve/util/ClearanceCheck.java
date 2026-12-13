package com.examofpve.util;

/**
 * 2.4.0：生物重置取点的"3×3×2 净空"判定（纯逻辑，便于单测）。
 *
 * <p>以脚部方块所在层为 y=0，检查 x/z 各 ±radius、y=0..height-1 的所有方块是否开放。
 * 这比 MobSpawner.isSpawnable() 的"脚/头各一格"更严格，能排除 1×1 竖井与密闭空气穴。</p>
 */
public final class ClearanceCheck {

    private ClearanceCheck() {
    }

    /** 方块访问抽象：传入世界坐标，返回该格是否可站立（非固体、非液体、非火）。 */
    public interface BlockAccess {
        boolean isOpen(int x, int y, int z);
    }

    public static boolean hasClearance(BlockAccess access, int x, int y, int z, int radius, int height) {
        if (access == null || radius < 0 || height <= 0) {
            return false;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = 0; dy < height; dy++) {
                    if (!access.isOpen(x + dx, y + dy, z + dz)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
