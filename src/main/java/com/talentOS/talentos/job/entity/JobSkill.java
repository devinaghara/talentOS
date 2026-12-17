package com.talentOS.talentos.job.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import com.talentOS.talentos.common.text.SkillNames;

/**
 * One skill line of a job or template. An {@code @Embeddable}: a value with no id of its own, stored in the
 * owner's collection table (job_skills / job_template_skills) and deleted with its owner.
 *
 * <p>A record works as an embeddable since Hibernate 6.2: immutable, with equals/hashCode for free.
 */
@Embeddable
public record JobSkill(

        @Column(name = "name", nullable = false, length = JobSkill.NAME_MAX_LENGTH)
        String name,

        @Enumerated(EnumType.STRING)
        @Column(name = "requirement", nullable = false, length = 10)
        SkillRequirement requirement
) {

    public static final int NAME_MAX_LENGTH = SkillNames.MAX_LENGTH;
}
