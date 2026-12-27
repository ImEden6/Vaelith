package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

// Players have these from 1.20.5 on. Here they start at 0 and get added to what the game uses
public class VaelithAttributes {

    public static final Attribute ENTITY_INTERACTION_RANGE = new RangedAttribute("attribute.name.vaelith.entity_interaction_range", 0, 0, 64).setSyncable(true);
    public static final Attribute SWEEPING_DAMAGE_RATIO = new RangedAttribute("attribute.name.vaelith.sweeping_damage_ratio", 0, 0, 1).setSyncable(true);

    public static void init() {
        Services.REGISTRY.registerAttribute("entity_interaction_range", ENTITY_INTERACTION_RANGE);
        Services.REGISTRY.registerAttribute("sweeping_damage_ratio", SWEEPING_DAMAGE_RATIO);
    }
}
