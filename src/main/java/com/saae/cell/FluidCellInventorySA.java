package com.saae.cell;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import appeng.api.AEApi;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.ISaveProvider;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IItemList;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * AE2 StorageChannel.FLUIDS inventory backed by 64-bit mB counts in ItemStack NBT ("saaeFluidCell").
 * Supports multi-type and mono-type tiers, Cell Workbench whitelist/blacklist formatting via Inverter Card,
 * exact remainder handling, and AE2 ME Drive / ME Chest LED status codes.
 */
public class FluidCellInventorySA implements IMEInventoryHandler<IAEFluidStack> {

    public static final String NBT_STORED = "saaeFluidCell";
    private static final String KEY_FLUID = "F";
    private static final String KEY_AMOUNT = "A";

    private final ItemStack cellStack;
    private final ISaveProvider saveProvider;
    private final FluidCellTierSA tier;
    private final Map<String, Long> stored = new LinkedHashMap<String, Long>();
    private final Set<String> filterFluids = new LinkedHashSet<String>();
    private boolean inverted;
    private long usedMb;

    public FluidCellInventorySA(ItemStack cellStack, ISaveProvider saveProvider) {
        this.cellStack = cellStack;
        this.saveProvider = saveProvider;
        this.tier = FluidCellTierSA.byMeta(cellStack == null ? 0 : cellStack.getItemDamage());
        loadFromNbt();
        loadFilterAndUpgrades();
    }

    private void loadFromNbt() {
        stored.clear();
        usedMb = 0L;
        if (cellStack == null || !cellStack.hasTagCompound()) {
            return;
        }
        NBTTagCompound root = cellStack.getTagCompound();
        if (!root.hasKey(NBT_STORED, Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList list = root.getTagList(NBT_STORED, Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            String name = entry.getString(KEY_FLUID);
            long amount = entry.getLong(KEY_AMOUNT);
            if (name == null || name.isEmpty() || amount <= 0L) {
                continue;
            }
            Long prev = stored.get(name);
            long next = (prev == null ? 0L : prev.longValue()) + amount;
            stored.put(name, Long.valueOf(next));
            usedMb += amount;
        }
    }

    private void loadFilterAndUpgrades() {
        filterFluids.clear();
        inverted = false;
        if (cellStack == null || !cellStack.hasTagCompound()) {
            return;
        }
        CellNbtInventorySA cfg = new CellNbtInventorySA(cellStack, CellNbtInventorySA.NBT_CONFIG, 63, 1, false);
        for (int i = 0; i < cfg.getSizeInventory(); i++) {
            Fluid f = CellNbtInventorySA.extractFluid(cfg.getStackInSlot(i));
            if (f != null && f.getName() != null && !f.getName().isEmpty()) {
                filterFluids.add(f.getName());
            }
        }
        CellNbtInventorySA upg = new CellNbtInventorySA(cellStack, CellNbtInventorySA.NBT_UPGRADES, 1, 1, true);
        for (int i = 0; i < upg.getSizeInventory(); i++) {
            if (CellNbtInventorySA.isInverterCard(upg.getStackInSlot(i))) {
                inverted = true;
                break;
            }
        }
    }

    private void saveToNbt() {
        if (cellStack == null) {
            return;
        }
        NBTTagCompound root = cellStack.getTagCompound();
        if (stored.isEmpty()) {
            if (root != null) {
                root.removeTag(NBT_STORED);
                if (root.hasNoTags()) {
                    cellStack.setTagCompound(null);
                }
            }
            return;
        }
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, Long> e : stored.entrySet()) {
            long amount = e.getValue() == null ? 0L : e.getValue().longValue();
            if (amount <= 0L) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString(KEY_FLUID, e.getKey());
            entry.setLong(KEY_AMOUNT, amount);
            list.appendTag(entry);
        }
        if (list.tagCount() == 0) {
            if (root != null) {
                root.removeTag(NBT_STORED);
                if (root.hasNoTags()) {
                    cellStack.setTagCompound(null);
                }
            }
            return;
        }
        if (root == null) {
            root = new NBTTagCompound();
            cellStack.setTagCompound(root);
        }
        root.setTag(NBT_STORED, list);
    }

    public FluidCellTierSA getTier() {
        return tier;
    }

    public long getUsedMb() {
        return usedMb;
    }

    public long getCapacityMb() {
        return tier.capacityMb;
    }

    public int getUsedTypes() {
        return stored.size();
    }

    public int getMaxTypes() {
        return tier.maxTypes;
    }

    public boolean isEmpty() {
        return usedMb <= 0L || stored.isEmpty();
    }

    public boolean isFormatted() {
        return !filterFluids.isEmpty();
    }

    public boolean isInverted() {
        return inverted;
    }

    public Set<String> getFilterFluids() {
        return Collections.unmodifiableSet(filterFluids);
    }

    public Map<String, Long> getStoredSnapshot() {
        return Collections.unmodifiableMap(stored);
    }

    public boolean allowsFluid(Fluid fluid) {
        if (fluid == null || fluid.getName() == null) {
            return false;
        }
        if (filterFluids.isEmpty()) {
            return true;
        }
        boolean listed = filterFluids.contains(fluid.getName());
        return inverted ? !listed : listed;
    }

    /**
     * AE2 ME Drive / ME Chest cell status code:
     * 1 = empty (green), 2 = partial (blue/cyan), 3 = types full (orange), 4 = bytes/volume full (red).
     * Mono cells report 2 (partial) while holding their single fluid with remaining space so they do not
     * appear "types full" after the very first bucket.
     */
    public int getStatus() {
        if (usedMb <= 0L || stored.isEmpty()) {
            return 1;
        }
        if (usedMb >= tier.capacityMb) {
            return 4;
        }
        if (!tier.mono && stored.size() >= tier.maxTypes) {
            return 3;
        }
        return 2;
    }

    @Override
    public IAEFluidStack injectItems(IAEFluidStack input, Actionable mode, BaseActionSource src) {
        if (input == null || input.getStackSize() <= 0L) {
            return null;
        }
        Fluid fluid = input.getFluid();
        if (fluid == null || !allowsFluid(fluid)) {
            return input;
        }
        long free = tier.capacityMb - usedMb;
        if (free <= 0L) {
            return input;
        }
        String name = fluid.getName();
        Long curObj = stored.get(name);
        if (curObj == null && stored.size() >= tier.maxTypes) {
            return input;
        }
        long want = input.getStackSize();
        long accept = want < free ? want : free;
        if (accept <= 0L) {
            return input;
        }
        if (mode == Actionable.MODULATE) {
            long prev = curObj == null ? 0L : curObj.longValue();
            stored.put(name, Long.valueOf(prev + accept));
            usedMb += accept;
            saveToNbt();
            if (saveProvider != null) {
                saveProvider.saveChanges(this);
            }
        }
        if (accept >= want) {
            return null;
        }
        IAEFluidStack remainder = input.copy();
        remainder.setStackSize(want - accept);
        return remainder;
    }

    @Override
    public IAEFluidStack extractItems(IAEFluidStack request, Actionable mode, BaseActionSource src) {
        if (request == null || request.getStackSize() <= 0L) {
            return null;
        }
        Fluid fluid = request.getFluid();
        if (fluid == null) {
            return null;
        }
        String name = fluid.getName();
        Long curObj = stored.get(name);
        if (curObj == null || curObj.longValue() <= 0L) {
            return null;
        }
        long cur = curObj.longValue();
        long want = request.getStackSize();
        long take = want < cur ? want : cur;
        if (take <= 0L) {
            return null;
        }
        if (mode == Actionable.MODULATE) {
            long left = cur - take;
            if (left <= 0L) {
                stored.remove(name);
            } else {
                stored.put(name, Long.valueOf(left));
            }
            usedMb -= take;
            if (usedMb < 0L) {
                usedMb = 0L;
            }
            saveToNbt();
            if (saveProvider != null) {
                saveProvider.saveChanges(this);
            }
        }
        IAEFluidStack out = request.copy();
        out.setStackSize(take);
        return out;
    }

    @Override
    public IItemList<IAEFluidStack> getAvailableItems(IItemList<IAEFluidStack> out) {
        for (Map.Entry<String, Long> e : stored.entrySet()) {
            long amount = e.getValue() == null ? 0L : e.getValue().longValue();
            if (amount <= 0L) {
                continue;
            }
            Fluid fluid = FluidRegistry.getFluid(e.getKey());
            if (fluid == null) {
                continue;
            }
            IAEFluidStack stack = AEApi.instance().storage().createFluidStack(new FluidStack(fluid, 1));
            if (stack != null) {
                stack.setStackSize(amount);
                out.add(stack);
            }
        }
        return out;
    }

    @Override
    public StorageChannel getChannel() {
        return StorageChannel.FLUIDS;
    }

    @Override
    public AccessRestriction getAccess() {
        return AccessRestriction.READ_WRITE;
    }

    @Override
    public boolean isPrioritized(IAEFluidStack input) {
        if (input == null || input.getFluid() == null) {
            return false;
        }
        return isFormatted() && !inverted && filterFluids.contains(input.getFluid().getName());
    }

    @Override
    public boolean canAccept(IAEFluidStack input) {
        return input != null && input.getFluid() != null && allowsFluid(input.getFluid());
    }

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public int getSlot() {
        return 0;
    }

    @Override
    public boolean validForPass(int pass) {
        if (pass == 1) {
            return isFormatted() && !inverted;
        }
        return !isFormatted() || inverted;
    }
}
