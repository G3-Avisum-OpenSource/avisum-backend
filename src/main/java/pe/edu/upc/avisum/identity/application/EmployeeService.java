package pe.edu.upc.avisum.identity.application;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.upc.avisum.identity.domain.model.Employee;
import pe.edu.upc.avisum.identity.domain.model.EmployeeStatus;
import pe.edu.upc.avisum.identity.infrastructure.persistence.EmployeeRepository;
import pe.edu.upc.avisum.shared.exception.ConflictException;
import pe.edu.upc.avisum.shared.exception.ForbiddenException;
import pe.edu.upc.avisum.shared.exception.NotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class EmployeeService {

    private final EmployeeRepository repository;

    public EmployeeService(EmployeeRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<Employee> findAll() {
        return repository.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public Employee get(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Empleado no encontrado"));
    }

    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }

    /**
     * Valida la identidad del conductor por su codigo (US01, US14).
     * Acepta minusculas, espacios y el prefijo "QR-". 404 si no existe, 403 si esta desactivado.
     */
    @Transactional(readOnly = true)
    public Employee validateByCode(String rawCode) {
        String code = rawCode.trim().toUpperCase().replaceFirst("^QR-", "");
        Employee employee = repository.findByEmployeeCode(code)
                .orElseThrow(() -> new NotFoundException("Empleado no encontrado"));
        if (employee.getStatus() != EmployeeStatus.ACTIVE) {
            throw new ForbiddenException("Empleado desactivado");
        }
        return employee;
    }

    /** Alta sin correo (la usa el DataSeeder). */
    @Transactional
    public Employee create(String firstName, String lastName, String dni, String plateNumber, EmployeeStatus status) {
        return create(firstName, lastName, dni, plateNumber, null, status);
    }

    /** Alta de conductor: el servidor asigna el menor codigo EMP-### libre (reutiliza los de eliminados). */
    @Transactional
    public Employee create(String firstName, String lastName, String dni, String plateNumber,
                           String email, EmployeeStatus status) {
        if (repository.existsByDni(dni)) {
            throw new ConflictException("Ya existe un conductor con este DNI");
        }
        Employee employee = repository.save(
                new Employee(firstName.trim(), lastName.trim(), dni, plateNumber.trim().toUpperCase()));
        if (email != null && !email.isBlank()) {
            employee.setEmail(email.trim().toLowerCase());
        }
        if (status != null) {
            employee.setStatus(status);
        }
        employee.setEmployeeCode(nextEmployeeCode());
        return repository.save(employee);
    }

    /** Devuelve el menor EMP-### libre: reutiliza los numeros de conductores eliminados. */
    private String nextEmployeeCode() {
        Set<Integer> used = new HashSet<>();
        for (String code : repository.findAllCodes()) {
            if (code != null && code.matches("EMP-\\d{1,6}")) {
                used.add(Integer.parseInt(code.substring(4)));
            }
        }
        int n = 1;
        while (used.contains(n)) {
            n++;
        }
        return String.format("EMP-%03d", n);
    }

    @Transactional
    public Employee update(Long id, String firstName, String lastName, String dni,
                           String plateNumber, String email, EmployeeStatus status) {
        Employee employee = get(id);

        if (firstName != null || lastName != null) {
            employee.updateName(
                    firstName != null ? firstName.trim() : employee.getFirstName(),
                    lastName != null ? lastName.trim() : employee.getLastName());
        }
        if (dni != null && !dni.equals(employee.getDni())) {
            if (repository.existsByDniAndIdNot(dni, id)) {
                throw new ConflictException("Ya existe un conductor con este DNI");
            }
            employee.setDni(dni);
        }
        if (plateNumber != null) {
            employee.setPlateNumber(plateNumber.trim().toUpperCase());
        }
        if (email != null) {
            employee.setEmail(email.isBlank() ? null : email.trim().toLowerCase());
        }
        if (status != null) {
            employee.setStatus(status);
        }
        return employee;
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(get(id));
    }
}