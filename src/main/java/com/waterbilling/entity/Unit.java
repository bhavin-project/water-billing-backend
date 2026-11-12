package com.waterbilling.entity;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "units")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Unit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String unitNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "block_id", nullable = false)
    private Block block;

    @OneToMany(mappedBy = "unit")
    @JsonIgnore
    private List<Bill> bills;

    @OneToMany(mappedBy = "unit")
    @JsonIgnore
    private List<MeterReading> readings;

    private String ownerName;

    private String contactNumber;

    private String email;

    private boolean active = true;
}