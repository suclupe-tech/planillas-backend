package com.planillapro.backend.horario;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Jornada y refrigerio de un día de la semana para una empresa, en la versión del horario que rige desde {@code vigenteDesde}. */
@Getter
@Setter
@Entity
@Table(name = "horario_empresa")
public class HorarioEmpresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    /** 1 = lunes ... 7 = domingo (ISO, igual que DayOfWeek). */
    /** Primer día en que rige esta versión del horario; {@link HorarioEmpresaService#INICIO} = desde el inicio. */
    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    @Column(name = "dia_semana", nullable = false)
    private Short diaSemana;

    @Column(name = "horas_jornada", nullable = false, precision = 4, scale = 2)
    private BigDecimal horasJornada;

    @Column(name = "minutos_refrigerio", nullable = false)
    private Integer minutosRefrigerio;
}
