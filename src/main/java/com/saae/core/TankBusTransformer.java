package com.saae.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** EC2 b200 checks access and filters first, then enters its generic Forge tank loop.
 * Dispatch Silicon Age tanks at that boundary, preserving the normal bus policy. */
public final class TankBusTransformer implements IClassTransformer, Opcodes {
    private static final String TARGET = "extracells.inventory.HandlerPartStorageFluid";
    private static final String STACK = "appeng/api/storage/data/IAEFluidStack";
    private static final String TANK = "Lnet/minecraftforge/fluids/IFluidHandler;";
    private static final String SIDE = "Lnet/minecraftforge/common/util/ForgeDirection;";
    private static final String PART = "extracells/part/PartFluidStorage";
    private static final String ACTION = "Lappeng/api/config/Actionable;";

    public byte[] transform(String name, String transformed, byte[] bytes) {
        if (!TARGET.equals(transformed) || bytes == null) return bytes;
        ClassNode cls = new ClassNode();
        new ClassReader(bytes).accept(cls, 0);
        int matched = 0;
        for (Object entry : cls.methods) {
            MethodNode method = (MethodNode) entry;
            if (method.name.equals("validForPass") && method.desc.equals("(I)Z")) {
                // In rv3 the second pass also visits unfiltered tanks visited in the first.
                // During simulation both passes would count the same free space.
                LabelNode original = new LabelNode();
                InsnList guard = new InsnList();
                guard.add(new VarInsnNode(ALOAD, 0));
                guard.add(new FieldInsnNode(GETFIELD, cls.name, "tank", TANK));
                guard.add(new VarInsnNode(ALOAD, 0));
                guard.add(new FieldInsnNode(GETFIELD, cls.name, "access", "Lappeng/api/config/AccessRestriction;"));
                guard.add(new VarInsnNode(ILOAD, 1));
                guard.add(new MethodInsnNode(INVOKESTATIC, "com/saae/storage/TankBusTransfer", "alreadyVisited",
                        "(" + TANK + "Lappeng/api/config/AccessRestriction;I)Z", false));
                guard.add(new JumpInsnNode(IFEQ, original));
                guard.add(new InsnNode(ICONST_0));
                guard.add(new InsnNode(IRETURN));
                guard.add(original);
                guard.add(new FrameNode(F_SAME, 0, null, 0, null));
                method.instructions.insert(guard);
                matched++;
                continue;
            }
            if (!(method.name.equals("injectItems") || method.name.equals("extractItems"))) continue;
            if (!method.desc.startsWith("(L" + STACK + ";" + ACTION)) continue;
            for (AbstractInsnNode n = method.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!(n instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode)n;
                if (!STACK.equals(call.owner) || !"getFluidStack".equals(call.name)) continue;
                AbstractInsnNode load = n.getPrevious();
                if (!(load instanceof VarInsnNode) || load.getOpcode() != ALOAD || ((VarInsnNode)load).var != 1) continue;
                InsnList ins = new InsnList();
                LabelNode ordinaryTank = new LabelNode();
                ins.add(new VarInsnNode(ALOAD, 0));
                ins.add(new FieldInsnNode(GETFIELD, cls.name, "tank", TANK));
                ins.add(new TypeInsnNode(INSTANCEOF, "com/sc/tileentity/TileEntityTankSC"));
                ins.add(new JumpInsnNode(IFEQ, ordinaryTank));
                ins.add(new VarInsnNode(ALOAD, 0));
                ins.add(new FieldInsnNode(GETFIELD, cls.name, "tank", TANK));
                ins.add(new VarInsnNode(ALOAD, 0));
                ins.add(new FieldInsnNode(GETFIELD, cls.name, "node", "L" + PART + ";"));
                ins.add(new MethodInsnNode(INVOKEVIRTUAL, PART, "getSide", "()" + SIDE, false));
                ins.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraftforge/common/util/ForgeDirection", "getOpposite", "()" + SIDE, false));
                ins.add(new VarInsnNode(ALOAD, 1));
                ins.add(new VarInsnNode(ALOAD, 2));
                ins.add(new MethodInsnNode(INVOKESTATIC, "com/saae/storage/TankBusTransfer", method.name,
                        "(" + TANK + SIDE + "L" + STACK + ";" + ACTION + ")L" + STACK + ";", false));
                ins.add(new InsnNode(ARETURN));
                ins.add(ordinaryTank);
                ins.add(new FrameNode(F_SAME, 0, null, 0, null));
                method.instructions.insertBefore(load, ins);
                matched++;
                break;
            }
        }
        if (matched != 3) return bytes;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cls.accept(writer);
        return writer.toByteArray();
    }
}
