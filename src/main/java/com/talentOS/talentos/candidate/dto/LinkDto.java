package com.talentOS.talentos.candidate.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.candidate.entity.CandidateLink;
import com.talentOS.talentos.candidate.entity.LinkType;

public record LinkDto(

        @Schema(example = "GITHUB")
        @NotNull(message = "Link type is required")
        LinkType type,

        @Schema(example = "https://github.com/riya")
        @NotBlank(message = "URL is required")
        @Size(max = CandidateLink.URL_MAX_LENGTH, message = "URL must be at most 500 characters")
        @Pattern(regexp = "(?i)^https?://\\S+$", message = "URL must start with http:// or https://")
        String url
) {

    public CandidateLink toEmbeddable() {
        return new CandidateLink(type, url);
    }

    public static LinkDto from(CandidateLink value) {
        return new LinkDto(value.type(), value.url());
    }
}
