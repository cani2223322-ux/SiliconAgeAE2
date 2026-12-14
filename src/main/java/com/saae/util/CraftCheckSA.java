package com.saae.util;

import java.util.Map;

import appeng.api.networking.crafting.CraftingItemList;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.storage.data.IAEItemStack;
import appeng.me.cluster.implementations.CraftingCPUCluster;

/**
 * Reliable AE2 crafting status checks.
 *
 * AE2's ICraftingGrid.isRequesting(what) only inspects CraftingCPUCluster.waitingFor (green "Crafting" items)
 * and misses yellow "Scheduled" (PENDING) items waiting on intermediate sub-crafts, which caused gateways and
 * pattern interfaces to spawn duplicate orders across every free CPU.
 */
public final class CraftCheckSA {

    private CraftCheckSA() {
    }

    /** True if `what` is currently ACTIVE (green) or PENDING/Scheduled (yellow) in any busy CPU on the grid. */
    public static boolean isInAnyCpu(ICraftingGrid cg, IAEItemStack what) {
        if (cg == null || what == null) {
            return false;
        }
        if (cg.isRequesting(what)) {
            return true;
        }
        for (ICraftingCPU cpu : cg.getCpus()) {
            if (cpu == null || !cpu.isBusy()) {
                continue;
            }
            if (cpu instanceof CraftingCPUCluster) {
                CraftingCPUCluster cluster = (CraftingCPUCluster) cpu;
                try {
                    IAEItemStack act = cluster.getItemStack(what, CraftingItemList.ACTIVE);
                    if (act != null && act.getStackSize() > 0L) {
                        return true;
                    }
                    IAEItemStack pend = cluster.getItemStack(what, CraftingItemList.PENDING);
                    if (pend != null && pend.getStackSize() > 0L) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }

    /** True if a previously submitted ICraftingLink under `key` is still running (neither done nor canceled). */
    public static boolean isLinkActive(Map<String, ICraftingLink> links, String key) {
        return isLinkActive(null, links, key);
    }

    /**
     * Same as {@link #isLinkActive(Map, String)}, plus cross-checks against live busy CPUs on `cg`.
     * AE2 standalone links (submitted with requester=null) never receive markDone(), so verifying that
     * a busy CPU still holds the same craftingID prevents stale links from blocking repeat orders.
     */
    public static boolean isLinkActive(ICraftingGrid cg, Map<String, ICraftingLink> links, String key) {
        if (links == null || key == null) {
            return false;
        }
        ICraftingLink link = links.get(key);
        if (link == null) {
            return false;
        }
        if (link.isDone() || link.isCanceled()) {
            links.remove(key);
            return false;
        }
        if (cg != null) {
            String id = link.getCraftingID();
            boolean foundBusy = false;
            for (ICraftingCPU cpu : cg.getCpus()) {
                if (cpu instanceof CraftingCPUCluster && cpu.isBusy()) {
                    ICraftingLink cpuLink = ((CraftingCPUCluster) cpu).getLastCraftingLink();
                    if (cpuLink != null && id != null && id.equals(cpuLink.getCraftingID())) {
                        foundBusy = true;
                        break;
                    }
                }
            }
            if (!foundBusy) {
                links.remove(key);
                return false;
            }
        }
        return true;
    }

    public static void trackLink(Map<String, ICraftingLink> links, String key, ICraftingLink link) {
        if (links == null || key == null || link == null) {
            return;
        }
        if (!link.isDone() && !link.isCanceled()) {
            links.put(key, link);
        }
    }

    private static java.lang.reflect.Field finalOutputField;
    private static boolean finalOutputChecked;

    /**
     * Cancels any busy AE2 crafting CPU whose direct finalOutput matches `what` (leaving larger parent jobs intact).
     * Returns true if at least one matching CPU was canceled.
     */
    public static boolean cancelDirectCpuJob(ICraftingGrid cg, IAEItemStack what) {
        if (cg == null || what == null) {
            return false;
        }
        if (!finalOutputChecked) {
            finalOutputChecked = true;
            try {
                java.lang.reflect.Field f = CraftingCPUCluster.class.getDeclaredField("finalOutput");
                f.setAccessible(true);
                finalOutputField = f;
            } catch (Throwable ignored) {
            }
        }
        if (finalOutputField == null) {
            return false;
        }
        boolean canceled = false;
        for (ICraftingCPU cpu : cg.getCpus()) {
            if (!(cpu instanceof CraftingCPUCluster) || !cpu.isBusy()) {
                continue;
            }
            CraftingCPUCluster cluster = (CraftingCPUCluster) cpu;
            try {
                Object outObj = finalOutputField.get(cluster);
                if (outObj instanceof IAEItemStack && what.isSameType((IAEItemStack) outObj)) {
                    cluster.cancel();
                    canceled = true;
                }
            } catch (Throwable ignored) {
            }
        }
        return canceled;
    }
}
