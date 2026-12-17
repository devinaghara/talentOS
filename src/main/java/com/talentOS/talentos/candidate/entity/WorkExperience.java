package com.talentOS.talentos.candidate.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** One position in a candidate's work history. {@code endDate == null} means "current job". */
@Embeddable
public record WorkExperience(

        @Column(name = "title", nullable = false, length = 150)
        String title,

        @Column(name = "company", nullable = false, length = 150)
        String company,

        @Column(name = "start_date", nullable = false)
        LocalDate startDate,

        @Column(name = "end_date")
        LocalDate endDate,

        @Column(name = "description", length = 2000)
        String description
) {
}
