package com.example.database.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.util.Properties;

@Configuration
public class MultiDataSourceConfig {

    // Simple holder to bind datasource properties without relying on Spring's DataSourceProperties
    public static class DataSourceSettings {
        private String url;
        private String username;
        private String password;
        private String driverClassName;

        // getters / setters
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getDriverClassName() { return driverClassName; }
        public void setDriverClassName(String driverClassName) { this.driverClassName = driverClassName; }
    }

    @Bean
    @ConfigurationProperties(prefix = "spring.datasource.mysql")
    public DataSourceSettings mysqlSettings() {
        return new DataSourceSettings();
    }

    @Bean(name = "mysqlDataSource")
    public DataSource mysqlDataSource() {
        DataSourceSettings s = mysqlSettings();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(s.getDriverClassName());
        ds.setUrl(s.getUrl());
        ds.setUsername(s.getUsername());
        ds.setPassword(s.getPassword());
        return ds;
    }

    @Bean
    @ConfigurationProperties(prefix = "spring.datasource.oracle")
    public DataSourceSettings oracleSettings() {
        return new DataSourceSettings();
    }

    @Bean(name = "oracleDataSource")
    public DataSource oracleDataSource() {
        DataSourceSettings s = oracleSettings();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(s.getDriverClassName());
        ds.setUrl(s.getUrl());
        ds.setUsername(s.getUsername());
        ds.setPassword(s.getPassword());
        return ds;
    }

    @Bean
    @ConfigurationProperties(prefix = "spring.datasource.sqlserver")
    public DataSourceSettings sqlServerSettings() {
        return new DataSourceSettings();
    }

    @Bean(name = "sqlServerDataSource")
    public DataSource sqlServerDataSource() {
        DataSourceSettings s = sqlServerSettings();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(s.getDriverClassName());
        ds.setUrl(s.getUrl());
        ds.setUsername(s.getUsername());
        ds.setPassword(s.getPassword());
        return ds;
    }

    private LocalContainerEntityManagerFactoryBean buildEntityManagerFactory(DataSource ds, String persistenceUnitName) {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setDataSource(ds);
        emf.setPackagesToScan("com.example.database.entity");
        emf.setPersistenceUnitName(persistenceUnitName);

        HibernateJpaVendorAdapter vendor = new HibernateJpaVendorAdapter();
        vendor.setGenerateDdl(true);
        vendor.setShowSql(false);
        emf.setJpaVendorAdapter(vendor);

        // Basic Hibernate properties — customize later if needed
        Properties jpaProps = new Properties();
        emf.setJpaProperties(jpaProps);
        return emf;
    }

    @Bean(name = "mysqlEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean mysqlEntityManagerFactory() {
        return buildEntityManagerFactory(mysqlDataSource(), "mysqlPU");
    }

    @Bean(name = "mysqlTransactionManager")
    public PlatformTransactionManager mysqlTransactionManager() {
        return new JpaTransactionManager(mysqlEntityManagerFactory().getObject());
    }

    @Bean(name = "oracleEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean oracleEntityManagerFactory() {
        return buildEntityManagerFactory(oracleDataSource(), "oraclePU");
    }

    @Bean(name = "oracleTransactionManager")
    public PlatformTransactionManager oracleTransactionManager() {
        return new JpaTransactionManager(oracleEntityManagerFactory().getObject());
    }

    @Bean(name = "sqlServerEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean sqlServerEntityManagerFactory() {
        return buildEntityManagerFactory(sqlServerDataSource(), "sqlServerPU");
    }

    @Bean(name = "sqlServerTransactionManager")
    public PlatformTransactionManager sqlServerTransactionManager() {
        return new JpaTransactionManager(sqlServerEntityManagerFactory().getObject());
    }

}
