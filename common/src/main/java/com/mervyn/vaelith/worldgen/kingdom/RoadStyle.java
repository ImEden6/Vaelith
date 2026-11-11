package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record RoadStyle(
        int plazaLampSpacing,
        int avenueLampSpacing,
        int streetLampSpacing,
        int lampPostHeight,
        int plazaBorder,
        int plazaGrid,
        boolean plazaStatues,
        boolean avenueSpine
) {

    public static final RoadStyle DEFAULT = new RoadStyle(8, 10, 14, 2, 2, 6, true, true);

    public static final Codec<RoadStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(4, 32).optionalFieldOf("plaza_lamp_spacing", DEFAULT.plazaLampSpacing).forGetter(RoadStyle::plazaLampSpacing),
            Codec.intRange(4, 32).optionalFieldOf("avenue_lamp_spacing", DEFAULT.avenueLampSpacing).forGetter(RoadStyle::avenueLampSpacing),
            Codec.intRange(4, 32).optionalFieldOf("street_lamp_spacing", DEFAULT.streetLampSpacing).forGetter(RoadStyle::streetLampSpacing),
            Codec.intRange(0, 4).optionalFieldOf("lamp_post_height", DEFAULT.lampPostHeight).forGetter(RoadStyle::lampPostHeight),
            Codec.intRange(1, 4).optionalFieldOf("plaza_border", DEFAULT.plazaBorder).forGetter(RoadStyle::plazaBorder),
            Codec.intRange(0, 16).optionalFieldOf("plaza_grid", DEFAULT.plazaGrid).forGetter(RoadStyle::plazaGrid),
            Codec.BOOL.optionalFieldOf("plaza_statues", DEFAULT.plazaStatues).forGetter(RoadStyle::plazaStatues),
            Codec.BOOL.optionalFieldOf("avenue_spine", DEFAULT.avenueSpine).forGetter(RoadStyle::avenueSpine)
    ).apply(i, RoadStyle::new));
}
