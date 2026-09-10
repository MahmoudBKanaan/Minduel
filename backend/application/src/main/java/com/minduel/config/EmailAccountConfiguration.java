package com.minduel.config;

import com.minduel.application.application.EmailAccountService.EmailCodeSender;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration(proxyBeanMethods = false)
class EmailAccountConfiguration {
    @Bean
    EmailCodeSender emailCodeSender(JavaMailSender sender, RuntimeProperties.Mail settings) {
        return (email, language, code, purpose) -> {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(settings.from());
            message.setTo(email);
            boolean arabic = "ar".equals(language);
            message.setSubject(arabic ? "رمز التحقق من Minduel" : "Your Minduel verification code");
            message.setText(
                    arabic
                            ? "رمز التحقق الخاص بك: " + code
                                    + "\nينتهي خلال 10 دقائق. لا تشاركه مع أي شخص. إذا لم تطلبه فتجاهل هذه الرسالة."
                            : "Your verification code: " + code
                                    + "\nIt expires in 10 minutes. Do not share it. If you did not request this code, ignore this message.");
            sender.send(message);
        };
    }
}
