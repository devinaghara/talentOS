package com.talentOS.talentos.job.entity;

/** How important a skill is for a job. Skill names are free text until Skill Intelligence (M10) adds a taxonomy. */
public enum SkillRequirement {
    /** Must-have: a job cannot be published without at least one. */
    REQUIRED,
    /** Nice-to-have. */
    PREFERRED
}
