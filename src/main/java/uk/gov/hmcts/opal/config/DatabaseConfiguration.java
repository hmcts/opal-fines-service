package uk.gov.hmcts.opal.config;

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import javax.sql.DataSource;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.jpa.boot.spi.IntegratorProvider;
import org.hibernate.type.BasicArrayType;
import org.hibernate.type.StandardBasicTypes;
import org.hibernate.type.descriptor.java.ArrayJavaType;
import org.hibernate.type.descriptor.java.LongJavaType;
import org.hibernate.type.descriptor.jdbc.ArrayJdbcType;
import org.hibernate.type.descriptor.jdbc.BigIntJdbcType;
import org.postgresql.PGProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class DatabaseConfiguration {

    @Bean
    public HibernatePropertiesCustomizer documentInstanceArrayType() {
        return properties -> properties.put("hibernate.integrator_provider", (IntegratorProvider) () -> List.of(
            new Integrator() {
                @Override
                public void integrate(Metadata metadata, BootstrapContext bootstrapContext,
                    SessionFactoryImplementor sessionFactory) {
                    // Named procedure parameters need this mapping registered before their metadata is resolved.
                    var types = bootstrapContext.getTypeConfiguration();
                    types.getBasicTypeRegistry().register(new BasicArrayType<>(
                        types.getBasicTypeRegistry().resolve(StandardBasicTypes.LONG),
                        new ArrayJdbcType(BigIntJdbcType.INSTANCE),
                        new ArrayJavaType<>(LongJavaType.INSTANCE)
                    ));
                }
            }
        ));
    }

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    public DataSourceProperties dataSourceProperties() {
        return new DataSourceProperties();
    }

    @Primary
    @Bean
    public DataSource dataSource() {
        HikariDataSource dataSource = dataSourceProperties().initializeDataSourceBuilder()
            .type(HikariDataSource.class).build();
        // PostgreSQL error details can contain the full row, including personal data.
        dataSource.addDataSourceProperty(PGProperty.LOG_SERVER_ERROR_DETAIL.getName(), "false");
        return dataSource;
    }

    @Bean
    public TransactionAwareDataSourceProxy transactionAwareDataSourceProxy(DataSource dataSource) {
        return new TransactionAwareDataSourceProxy(dataSource);
    }

    @Bean
    @Primary
    public PlatformTransactionManager transactionManager() {
        return new JpaTransactionManager();
    }

}
