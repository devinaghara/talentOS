package com.talentOS.talentos.candidate.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Years, not dates: education is usually known to the year, and that is all matching needs. */
@Embeddable
public record Education(

        @Column(name = "institution", nullable = false, length = 150)
        String institution,

        @Column(name = "degree", length = 150)
        String degree,

        @Column(name = "field_of_study", length = 150)
        String fieldOfStudy,

        @Column(name = "start_year")
        Integer startYear,

        @Column(name = "end_year")
        Integer endYear
) {
}
