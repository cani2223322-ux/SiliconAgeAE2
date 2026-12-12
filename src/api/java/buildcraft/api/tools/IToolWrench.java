package buildcraft.api.tools;

import net.minecraft.entity.player.EntityPlayer;

/** Compile-only stub for AE2 ToolNetworkTool's optional BuildCraft interface (never packed into our JAR). */
public interface IToolWrench {
    boolean canWrench(EntityPlayer player, int x, int y, int z);
    void wrenchUsed(EntityPlayer player, int x, int y, int z);
}
