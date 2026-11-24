package com.mervyn.vaelith.block;

import com.mervyn.vaelith.registry.VaelithBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class OathAltarBlockEntity extends BlockEntity {

    private String kingdomId = "";
    private String quarterId = "";
    private final List<ItemStack> placedRelics = new ArrayList<>();

    public OathAltarBlockEntity(BlockPos pos, BlockState state) {
        super(VaelithBlockEntities.OATH_ALTAR.get(), pos, state);
    }

    public String kingdomId() {
        return kingdomId;
    }

    public String quarterId() {
        return quarterId;
    }

    public List<ItemStack> placedRelics() {
        return placedRelics;
    }

    public void bind(String kingdomId, String quarterId) {
        if (this.kingdomId.equals(kingdomId) && this.quarterId.equals(quarterId)) {
            return;
        }
        this.kingdomId = kingdomId;
        this.quarterId = quarterId;
        setChanged();
    }

    public void addRelic(ItemStack stack) {
        if (!stack.isEmpty()) {
            placedRelics.add(stack.copyWithCount(1));
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("KingdomId", kingdomId);
        tag.putString("QuarterId", quarterId);
        ListTag list = new ListTag();
        for (ItemStack s : placedRelics) {
            list.add(s.save(registries));
        }
        tag.put("Relics", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        kingdomId = tag.getString("KingdomId");
        quarterId = tag.getString("QuarterId");
        placedRelics.clear();
        ListTag list = tag.getList("Relics", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack.parse(registries, list.getCompound(i)).ifPresent(placedRelics::add);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
