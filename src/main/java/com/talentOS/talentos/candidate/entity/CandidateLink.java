package com.talentOS.talentos.candidate.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public record CandidateLink(

        @Enumerated(EnumType.STRING)
        @Column(name = "type", nullable = false, length = 20)
        LinkType type,

        @Column(name = "url", nullable = false, length = CandidateLink.URL_MAX_LENGTH)
        String url
) {

    public static final int URL_MAX_LENGTH = 500;
}
