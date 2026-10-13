package com.talentOS.talentos.common.persistence;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface SampleEntityRepository extends JpaRepository<SampleEntity, UUID> {
}
