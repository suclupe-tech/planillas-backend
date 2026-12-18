package com.planillapro.backend.parametro;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

import com.planillapro.backend.parametro.dto.ParametroLegalRequestDTO;
import com.planillapro.backend.parametro.dto.ParametroLegalResponseDTO;
import com.planillapro.backend.shared.exception.BusinessException;

@Service
public class ParametroLegalService {

    public static final String UIT = "UIT";
    public static final String RMV = "RMV";
    public static final String ASIGNACION_FAMILIAR_PORCENTAJE = "ASIGNACION_FAMILIAR_PORCENTAJE";
    public static final String ONP_TASA = "ONP_TASA";
    public static final String ESSALUD_TASA = "ESSALUD_TASA";
    public static final String AFP_APORTE_OBLIGATORIO = "AFP_APORTE_OBLIGATORIO";
    public static final String AFP_PRIMA_SEGURO = "AFP_PRIMA_SEGURO";
    public static final String AFP_REMUNERACION_MAXIMA_ASEGURABLE = "AFP_REMUNERACION_MAXIMA_ASEGURABLE";
    public static final String AFP_COMISION_FLUJO_PREFIJO = "AFP_COMISION_FLUJO_";
    public static final String AFP_COMISION_MIXTA_FLUJO = "AFP_COMISION_MIXTA_FLUJO";
    public static final String BONIFICACION_EXTRAORDINARIA_PORCENTAJE = "BONIFICACION_EXTRAORDINARIA_PORCENTAJE";
    public static final String HORAS_EXTRA_SOBRETASA_PRIMER_TRAMO = "HORAS_EXTRA_SOBRETASA_PRIMER_TRAMO";
    public static final String HORAS_EXTRA_SOBRETASA_SEGUNDO_TRAMO = "HORAS_EXTRA_SOBRETASA_SEGUNDO_TRAMO";
    public static final String HORAS_EXTRA_HORAS_PRIMER_TRAMO = "HORAS_EXTRA_HORAS_PRIMER_TRAMO";
    public static final String JORNADA_DIARIA_HORAS = "JORNADA_DIARIA_HORAS";
    public static final String DESCANSO_SOBRETASA = "DESCANSO_SOBRETASA";

    private final ParametroLegalRepository parametroLegalRepository;

    public ParametroLegalService(ParametroLegalRepository parametroLegalRepository) {
        this.parametroLegalRepository = parametroLegalRepository;
    }

    public BigDecimal obtenerValor(String codigo, LocalDate fecha) {
        return parametroLegalRepository
                .findFirstByCodigoAndVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(codigo, fecha)
                .map(ParametroLegal::getValor)
                .orElseThrow(() -> new BusinessException(
                        "Falta el parámetro legal " + codigo + " vigente al " + fecha
                                + ". Regístralo en /api/parametros-legales"
                ));
    }

    public List<ParametroLegalResponseDTO> listar() {
        return parametroLegalRepository.findAllByOrderByCodigoAscVigenteDesdeDesc()
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public ParametroLegalResponseDTO crear(ParametroLegalRequestDTO request) {
        if (parametroLegalRepository.existsByCodigoAndVigenteDesde(
                request.getCodigo(),
                request.getVigenteDesde()
        )) {
            throw new BusinessException("Ya existe el parámetro " + request.getCodigo()
                    + " con vigencia desde " + request.getVigenteDesde());
        }

        ParametroLegal parametro = new ParametroLegal();
        parametro.setCodigo(request.getCodigo());
        parametro.setValor(request.getValor());
        parametro.setVigenteDesde(request.getVigenteDesde());
        parametro.setFuente(request.getFuente());
        parametro.setVerificado(Boolean.TRUE.equals(request.getVerificado()));
        parametro.setObservacion(request.getObservacion());

        return convertirAResponse(parametroLegalRepository.save(parametro));
    }

    private ParametroLegalResponseDTO convertirAResponse(ParametroLegal parametro) {
        ParametroLegalResponseDTO response = new ParametroLegalResponseDTO();

        response.setId(parametro.getId());
        response.setCodigo(parametro.getCodigo());
        response.setValor(parametro.getValor());
        response.setVigenteDesde(parametro.getVigenteDesde());
        response.setFuente(parametro.getFuente());
        response.setVerificado(parametro.getVerificado());
        response.setObservacion(parametro.getObservacion());
        response.setCreatedAt(parametro.getCreatedAt());

        return response;
    }
}
