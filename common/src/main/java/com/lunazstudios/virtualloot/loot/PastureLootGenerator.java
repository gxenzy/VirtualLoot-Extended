package com.lunazstudios.virtualloot.loot;

import com.cobblemon.mod.common.api.drop.DropEntry;
import com.cobblemon.mod.common.api.drop.DropTable;
import com.cobblemon.mod.common.api.drop.ItemDropEntry;
import com.cobblemon.mod.common.block.entity.PokemonPastureBlockEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.JsonElement;
import com.lunazstudios.virtualloot.config.PastureLootConfig;
import com.lunazstudios.virtualloot.integration.VirtualPastureInventory;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.List;

public final class PastureLootGenerator {
    private static final Method DROP_GET_COMPONENTS_METHOD = resolveGetComponentsMethod();

    private PastureLootGenerator() {
    }

    private static Method resolveGetComponentsMethod() {
        try {
            return ItemDropEntry.class.getMethod("getComponents");
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    public static void tick(Level world, BlockPos pos, PokemonPastureBlockEntity pasture) {
        if (!(world instanceof ServerLevel serverLevel)) {
            return;
        }

        PastureLootConfig config = PastureLootConfig.get();
        VirtualPastureInventory inventory = (VirtualPastureInventory) (Object) pasture;
        boolean changed = false;

        for (PokemonPastureBlockEntity.Tethering tethering : pasture.getTetheredPokemon()) {
            if (serverLevel.random.nextDouble() >= config.dropChancePerTick()) {
                continue;
            }

            Pokemon pokemon = tethering.getPokemon();
            if (pokemon == null || pokemon.isFainted()) {
                continue;
            }

            DropTable dropTable = pokemon.getForm().getDrops();
            List<DropEntry> drops = dropTable.getDrops(dropTable.getAmount(), pokemon);
            if (drops.isEmpty()) {
                continue;
            }

            DropEntry drop = drops.get(serverLevel.random.nextInt(drops.size()));
            if (!(drop instanceof ItemDropEntry itemDrop)) {
                continue;
            }

            ItemStack stack = createStack(serverLevel, itemDrop, config);
            if (!stack.isEmpty() && inventory.virtualloot$insertGenerated(stack)) {
                changed = true;
            }
        }

        if (changed) {
            pasture.setChanged();
        }
    }

    private static ItemStack createStack(ServerLevel world, ItemDropEntry drop, PastureLootConfig config) {
        String itemId = drop.getItem().toString();
        if (config.isBlacklisted(itemId)) {
            return ItemStack.EMPTY;
        }

        Item item = world.registryAccess().registryOrThrow(Registries.ITEM).get(drop.getItem());
        if (item == null) {
            return ItemStack.EMPTY;
        }

        int count = config.flattenItemQuantity() ? 1 : quantity(world, drop);
        if (count <= 0) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = new ItemStack(item, count);
        applyDropComponents(world, drop, stack);
        return stack;
    }

    /**
     * Applies drop data components across both Cobblemon 1.7.x (DataComponentMap)
     * and Cobblemon 1.8.x+ (JsonElement) without binding bytecode to either return type.
     */
    private static void applyDropComponents(ServerLevel world, ItemDropEntry drop, ItemStack stack) {
        if (DROP_GET_COMPONENTS_METHOD == null) {
            return;
        }
        try {
            Object rawComponents = DROP_GET_COMPONENTS_METHOD.invoke(drop);
            if (rawComponents == null) {
                return;
            }
            if (rawComponents instanceof JsonElement jsonElement) {
                DataComponentPatch.CODEC
                        .parse(world.registryAccess().createSerializationContext(JsonOps.INSTANCE), jsonElement)
                        .result()
                        .ifPresent(stack::applyComponentsAndValidate);
            } else if (rawComponents instanceof Iterable<?> iterable) {
                DataComponentPatch.Builder builder = DataComponentPatch.builder();
                for (Object entry : iterable) {
                    if (entry instanceof TypedDataComponent<?> typed) {
                        builder.set(typed);
                    }
                }
                stack.applyComponentsAndValidate(builder.build());
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static int quantity(ServerLevel world, ItemDropEntry drop) {
        if (drop.getQuantityRange() != null) {
            int first = drop.getQuantityRange().getFirst();
            int last = drop.getQuantityRange().getLast();
            return first + world.random.nextInt(last - first + 1);
        }
        return drop.getQuantity();
    }
}
