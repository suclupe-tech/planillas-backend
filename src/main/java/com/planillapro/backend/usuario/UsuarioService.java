package com.planillapro.backend.usuario;

import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.AccessDeniedAppException;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.cuenta.PoliticaPassword;
import com.planillapro.backend.planilla.AuditoriaPlanillaService;
import com.planillapro.backend.rol.Rol;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.usuario.dto.UsuarioActualizarDTO;
import com.planillapro.backend.usuario.dto.UsuarioRequestDTO;
import com.planillapro.backend.usuario.dto.UsuarioResponseDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.transaction.annotation.Transactional;

/**
 * Usuarios de cada empresa. El ADMIN_EMPRESA crea y administra los de su empresa con los roles
 * ADMIN_EMPRESA, RRHH y CONTADOR. Reglas para no dejar a una empresa sin acceso:
 * nadie se desactiva ni se cambia el rol a sí mismo, y siempre queda un ADMIN_EMPRESA activo.
 */
@Service
public class UsuarioService {

    static final String ADMIN_EMPRESA = "ADMIN_EMPRESA";
    /** Roles que un ADMIN_EMPRESA puede asignar (LECTURA aún no tiene permisos definidos). */
    static final Set<String> ROLES_DE_EMPRESA = Set.of(ADMIN_EMPRESA, "RRHH", "CONTADOR");

    private final UsuarioRepository usuarioRepository;
    private final EmpresaRepository empresaRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticatedUserService authenticatedUserService;
    // En la demo pública nadie puede crear más SUPER_ADMIN (app.plataforma.permitir-crear-super-admin=false).
    private final boolean permitirCrearSuperAdmin;
    private final AuditoriaPlanillaService auditoria;
    // En la demo, las cuentas públicas no se desactivan ni cambian de rol o contraseña.
    private final List<String> emailsProtegidos;
    private final int maxPorEmpresa;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            EmpresaRepository empresaRepository,
            RolRepository rolRepository,
            PasswordEncoder passwordEncoder,
            AuthenticatedUserService authenticatedUserService,
            AuditoriaPlanillaService auditoria,
            @Value("${app.plataforma.permitir-crear-super-admin:true}") boolean permitirCrearSuperAdmin,
            @Value("${app.usuarios.protegidos:}") List<String> emailsProtegidos,
            @Value("${app.usuarios.max-por-empresa:0}") int maxPorEmpresa
    ) {
        this.usuarioRepository = usuarioRepository;
        this.empresaRepository = empresaRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticatedUserService = authenticatedUserService;
        this.auditoria = auditoria;
        this.permitirCrearSuperAdmin = permitirCrearSuperAdmin;
        this.emailsProtegidos = emailsProtegidos;
        this.maxPorEmpresa = maxPorEmpresa;
    }

    @Transactional
    public UsuarioResponseDTO crear(UsuarioRequestDTO request) {
        authenticatedUserService.validarAccesoEmpresa(request.getEmpresaId());

        String email = Usuario.normalizarEmail(request.getEmail());
        if (usuarioRepository.existsByEmail(email)) {
            throw new BusinessException("Ya existe un usuario registrado con ese email");
        }

        Empresa empresa = empresaRepository.findById(request.getEmpresaId())
                .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));

        Rol rol = rolRepository.findById(request.getRolId())
                .orElseThrow(() -> new ResourceNotFoundException("Rol no encontrado"));

        validarRolAsignable(rol);

        if (maxPorEmpresa > 0 && usuarioRepository.countByEmpresaId(empresa.getId()) >= maxPorEmpresa) {
            throw new BusinessException("Este entorno permite hasta " + maxPorEmpresa
                    + " usuarios por empresa. En la demo se borran solos cuando el servidor se reinicia.");
        }

        Usuario usuario = new Usuario();
        usuario.setEmpresa(empresa);
        usuario.setRol(rol);
        usuario.setNombres(request.getNombres().trim());
        usuario.setApellidos(request.getApellidos().trim());
        usuario.setEmail(email);
        PoliticaPassword.validar(request.getPassword(), email, usuario.getNombres(), usuario.getApellidos());
        usuario.setPassword(passwordEncoder.encode(request.getPassword()));
        usuario.setEstado("ACTIVO");
        // La contraseña inicial la conoce quien creó el usuario: debe cambiarla al ingresar.
        usuario.setDebeCambiarPassword(true);

        Usuario usuarioGuardado = usuarioRepository.save(usuario);
        auditar(usuarioGuardado, "CREAR_USUARIO", "Se creó el usuario " + describir(usuarioGuardado)
                + " con el rol " + rol.getNombre());

        return convertirAResponse(usuarioGuardado);
    }

    public List<UsuarioResponseDTO> listar() {
        List<Usuario> usuarios = authenticatedUserService.esSuperAdmin()
                ? usuarioRepository.findAll()
                : usuarioRepository.findByEmpresaId(authenticatedUserService.obtenerEmpresaIdActual());

        return usuarios
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    public UsuarioResponseDTO buscarPorId(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        authenticatedUserService.validarAccesoEmpresa(usuario.getEmpresa().getId());

        return convertirAResponse(usuario);
    }

    @Transactional
    public UsuarioResponseDTO actualizar(Long id, UsuarioActualizarDTO request) {
        Usuario usuario = cargar(id);
        Rol rol = rolRepository.findById(request.rolId())
                .orElseThrow(() -> new ResourceNotFoundException("Rol no encontrado"));

        boolean cambiaRol = !rol.getId().equals(usuario.getRol().getId());
        if (cambiaRol) {
            validarRolAsignable(rol);
            if (esUsuarioActual(usuario)) {
                throw new BusinessException("No puedes cambiar tu propio rol. Pídeselo a otro administrador");
            }
            validarNoProtegido(usuario);
            if (!ADMIN_EMPRESA.equals(rol.getNombre())) {
                validarQueQuedeOtroAdmin(usuario);
            }
        }

        String rolAnterior = usuario.getRol().getNombre();
        usuario.setRol(rol);
        usuario.setNombres(request.nombres().trim());
        usuario.setApellidos(request.apellidos().trim());
        Usuario guardado = usuarioRepository.save(usuario);
        auditar(guardado, cambiaRol ? "CAMBIAR_ROL_USUARIO" : "ACTUALIZAR_USUARIO", cambiaRol
                ? "Se cambió el rol de " + describir(guardado) + " de " + rolAnterior + " a " + rol.getNombre()
                : "Se actualizaron los datos de " + describir(guardado));
        return convertirAResponse(guardado);
    }

    @Transactional
    public UsuarioResponseDTO cambiarEstado(Long id, String estado) {
        Usuario usuario = cargar(id);

        if ("INACTIVO".equals(estado)) {
            if (esUsuarioActual(usuario)) {
                throw new BusinessException("No puedes desactivar tu propio usuario");
            }
            validarNoProtegido(usuario);
            validarQueQuedeOtroAdmin(usuario);
        }

        boolean cambia = !estado.equals(usuario.getEstado());
        usuario.setEstado(estado);
        Usuario guardado = usuarioRepository.save(usuario);
        if (cambia) {
            boolean desactiva = "INACTIVO".equals(estado);
            auditar(guardado, desactiva ? "DESACTIVAR_USUARIO" : "ACTIVAR_USUARIO",
                    (desactiva ? "Se desactivó a " : "Se reactivó a ") + describir(guardado));
        }
        return convertirAResponse(guardado);
    }

    /** El administrador asigna una contraseña nueva (por ejemplo, si el usuario la olvidó). */
    @Transactional
    public UsuarioResponseDTO restablecerPassword(Long id, String password) {
        Usuario usuario = cargar(id);
        validarNoProtegido(usuario);
        PoliticaPassword.validar(password, usuario.getEmail(), usuario.getNombres(), usuario.getApellidos());
        usuario.setPassword(passwordEncoder.encode(password));
        // Quien la asignó la conoce: el usuario debe cambiarla, y sus sesiones abiertas se cierran.
        usuario.setDebeCambiarPassword(true);
        usuario.setPasswordCambiadoAt(LocalDateTime.now());
        Usuario guardado = usuarioRepository.save(usuario);
        // Nunca se guarda la contraseña en la auditoría: solo que fue cambiada y por quién.
        auditar(guardado, "RESTABLECER_PASSWORD", "Se asignó una contraseña nueva a " + describir(guardado));
        return convertirAResponse(guardado);
    }

    /** Los cambios de acceso quedan en la auditoría de la empresa, sin periodo ni trabajador. */
    private void auditar(Usuario afectado, String accion, String descripcion) {
        auditoria.registrar(afectado.getEmpresa(), null, null, null, accion, descripcion);
    }

    private static String describir(Usuario u) {
        return u.getNombres() + " " + u.getApellidos() + " (" + u.getEmail() + ")";
    }

    private Usuario cargar(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        authenticatedUserService.validarAccesoEmpresa(usuario.getEmpresa().getId());
        return usuario;
    }

    private void validarRolAsignable(Rol rol) {
        if (AuthenticatedUserService.ROL_SUPER_ADMIN.equals(rol.getNombre())) {
            if (!permitirCrearSuperAdmin || !authenticatedUserService.esSuperAdmin()) {
                throw new AccessDeniedAppException("No tienes permiso para asignar el rol SUPER_ADMIN");
            }
            return;
        }
        if (!ROLES_DE_EMPRESA.contains(rol.getNombre())) {
            throw new BusinessException("El rol " + rol.getNombre() + " no se puede asignar");
        }
    }

    private boolean esUsuarioActual(Usuario usuario) {
        return usuario.getId().equals(authenticatedUserService.obtenerUsuarioActual().getId());
    }

    private void validarNoProtegido(Usuario usuario) {
        if (emailsProtegidos.contains(usuario.getEmail())) {
            throw new BusinessException("Es una cuenta pública de la demo: no se puede desactivar"
                    + " ni cambiar su rol o contraseña");
        }
    }

    /** Si el usuario es un ADMIN_EMPRESA activo, debe quedar otro activo en su empresa. */
    private void validarQueQuedeOtroAdmin(Usuario usuario) {
        boolean esAdminActivo = ADMIN_EMPRESA.equals(usuario.getRol().getNombre())
                && "ACTIVO".equals(usuario.getEstado());
        if (esAdminActivo && usuarioRepository.countByEmpresaIdAndRolNombreAndEstadoAndIdNot(
                usuario.getEmpresa().getId(), ADMIN_EMPRESA, "ACTIVO", usuario.getId()) == 0) {
            throw new BusinessException("La empresa debe tener al menos un administrador activo");
        }
    }

    private UsuarioResponseDTO convertirAResponse(Usuario usuario) {
        UsuarioResponseDTO response = new UsuarioResponseDTO();

        response.setId(usuario.getId());

        response.setEmpresaId(usuario.getEmpresa().getId());
        response.setEmpresaRazonSocial(usuario.getEmpresa().getRazonSocial());

        response.setRolId(usuario.getRol().getId());
        response.setRolNombre(usuario.getRol().getNombre());

        response.setNombres(usuario.getNombres());
        response.setApellidos(usuario.getApellidos());
        response.setEmail(usuario.getEmail());
        response.setEstado(usuario.getEstado());

        response.setCreatedAt(usuario.getCreatedAt());
        response.setUpdatedAt(usuario.getUpdatedAt());

        return response;
    }
}