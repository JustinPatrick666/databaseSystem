package com.example.database.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "id_sequence")
public class IdSequence {
    @Id
    @Column(name = "seq_key", length = 100)
    private String key;

    @Column(name = "next_val")
    private Long nextVal;
}
