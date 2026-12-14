package vn.edu.center;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfiguration;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@ContextConfiguration(initializers = MySqlTestSchema.Initializer.class)
public @interface MySqlTestSchema {
    class Initializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            var factory = (DefaultListableBeanFactory) context.getBeanFactory();
            var env = context.getEnvironment();
            int port = env.getProperty("TEST_DB_PORT", Integer.class, 3306);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("TEST_DB_PORT must be between 1 and 65535");
            }
            String user = env.getProperty("TEST_DB_USER", "trungtam_test");
            String password = env.getRequiredProperty("TEST_DB_PASSWORD");
            String instance = "jdbc:mysql://127.0.0.1:" + port + "/";
            String options = "?connectionTimeZone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
            // No application schema or caller-supplied schema name is accepted.
            String schema = "j2eetest" + UUID.randomUUID().toString().replace("-", "");
            run(instance + options, user, password, "CREATE DATABASE `" + schema +
                    "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs");
            factory.registerDisposableBean(schema, () ->
                    run(instance + options, user, password, "DROP DATABASE IF EXISTS `" + schema + "`"));
            TestPropertyValues.of(
                    "spring.datasource.url=" + instance + schema + options,
                    "spring.datasource.username=" + user,
                    "spring.datasource.password=" + password
            ).applyTo(context);
        }

        private static void run(String url, String user, String password, String sql) {
            try (var db = DriverManager.getConnection(url, user, password);
                 var statement = db.createStatement()) {
                statement.execute(sql);
            } catch (SQLException e) {
                throw new IllegalStateException("Cannot manage temporary MySQL test schema; see README.", e);
            }
        }
    }
}
