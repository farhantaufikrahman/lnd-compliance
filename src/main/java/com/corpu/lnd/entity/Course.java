package com.corpu.lnd.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "courses")
@Getter
@Setter
@NoArgsConstructor
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "is_mandatory", nullable = false)
    private boolean mandatory;

    @Column(name = "passing_score", nullable = false)
    private Integer passingScore;

    @Column(name = "validity_months", nullable = false)
    private Integer validityMonths;
}