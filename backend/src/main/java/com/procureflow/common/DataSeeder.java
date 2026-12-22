package com.procureflow.common;

import com.procureflow.auth.AuthService;
import com.procureflow.auth.UserRepository;
import com.procureflow.security.Role;
import com.procureflow.supplier.Supplier;
import com.procureflow.supplier.SupplierRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first administrator, and optional demo accounts. All passwords come from the environment. */
@Component
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {
    private final AppProperties props;
    private final UserRepository users;
    private final SupplierRepository suppliers;
    private final AuthService auth;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var admin = props.admin();
        if (filled(admin.email()) && filled(admin.password()) && !users.existsByEmail(admin.email().toLowerCase())) {
            auth.createUser(admin.email(), admin.password(), "Administrator", Set.of(Role.SUPER_ADMIN));
        }
        var demo = props.demo();
        if (!demo.seed() || !filled(demo.password()) || users.existsByEmail("procurement@demo.local")) return;
        auth.createUser("procurement@demo.local", demo.password(), "Priya Procurement", Set.of(Role.PROCUREMENT_MANAGER));
        auth.createUser("finance@demo.local", demo.password(), "Farhan Finance", Set.of(Role.FINANCE_MANAGER));
        auth.createUser("employee@demo.local", demo.password(), "Esha Employee", Set.of(Role.EMPLOYEE));
        supplier(demo.password(), 1, "Nimbus Infotech Pvt Ltd", "07AAAAA0001A1Z5", "AAAAA0001A");
        supplier(demo.password(), 2, "Kaveri Office Systems", "29BBBBB0002B1Z3", "BBBBB0002B");
        supplier(demo.password(), 3, "Sahyadri Traders", "27CCCCC0003C1Z1", "CCCCC0003C");
    }

    private void supplier(String password, int n, String company, String gst, String pan) {
        String email = "supplier" + n + "@demo.local";
        var user = auth.createUser(email, password, company, Set.of(Role.SUPPLIER));
        Supplier s = new Supplier();
        s.setUserId(user.getId());
        s.setCompanyName(company);
        s.setContactPerson("Demo Contact " + n);
        s.setEmail(email);
        s.setPhone("+91 9000000000");
        s.setAddress("Demo address " + n);
        s.setGstNumber(gst);
        s.setPanNumber(pan);
        s.setCategory("IT Hardware");
        s.setStatus(Supplier.Status.APPROVED);
        suppliers.save(s);
    }

    private static boolean filled(String s) {
        return s != null && !s.isBlank();
    }
}
