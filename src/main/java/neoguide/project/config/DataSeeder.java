package neoguide.project.config;

import neoguide.project.model.User;
import neoguide.project.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Popula os usuários padrão de acesso local e as tabelas normativas ao subir a aplicação.
 *
 * Usuários criados (e-mail / senha):
 *   admin@neoguide.com   / admin123
 *   maria@neoguide.com   / maria123
 *   joao@neoguide.com    / joao1234
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final neoguide.project.config.seeder.NormativeDataSeeder normativeDataSeeder;
    private final boolean seedDemoData;

    public DataSeeder(UserRepository userRepository,
                      PasswordEncoder passwordEncoder,
                      neoguide.project.config.seeder.NormativeDataSeeder normativeDataSeeder,
                      @Value("${neoguide.seed.demo-data:true}") boolean seedDemoData) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.normativeDataSeeder = normativeDataSeeder;
        this.seedDemoData = seedDemoData;
    }

    @Override
    public void run(String... args) {
        if (seedDemoData) {
            seedUsers();
        }
        normativeDataSeeder.seedAll();
    }

    private void seedUsers() {
        if (userRepository.count() > 0) {
            return;
        }

        List<User> users = List.of(
                new User("Administrador", "admin@neoguide.com", passwordEncoder.encode("admin123"), "00000000000", neoguide.project.model.UserRole.ROLE_ANALISTA),
                new User("Maria Silva", "maria@neoguide.com", passwordEncoder.encode("maria123"), "11111111111", neoguide.project.model.UserRole.ROLE_PROJETISTA),
                new User("João Souza", "joao@neoguide.com", passwordEncoder.encode("joao1234"), "22222222222", neoguide.project.model.UserRole.ROLE_PROJETISTA)
        );

        userRepository.saveAll(users);
    }
}