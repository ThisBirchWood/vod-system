package com.ddf.vodsystem.media;

import com.ddf.vodsystem.clip.ClipResponseDTO;
import com.ddf.vodsystem.vod.VodResponseDTO;

import java.util.List;

public record RecyclingBinResponseDTO(
        List<ClipResponseDTO> clips,
        List<VodResponseDTO> vods
) {}
