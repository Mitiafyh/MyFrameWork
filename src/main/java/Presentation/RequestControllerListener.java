package Presentation;

import java.util.HashMap;
import java.util.Map;

import Utils.Mapping;
import Utils.Session;
import Utils.UrlMethod;
import Utils.Utilitaire;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.ApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;

public class RequestControllerListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        ServletContext servletContext = sce.getServletContext();
        ApplicationContext springContext = WebApplicationContextUtils.getWebApplicationContext(servletContext);

        String packageCible = servletContext.getInitParameter("packageToScan");
        if (packageCible == null || packageCible.isEmpty()) {
            throw new RuntimeException("Le paramètre 'packageToScan' n'est pas défini dans le fichier web.xml");
        }
        Map<UrlMethod, Mapping> mappingUrls;
        try {
            mappingUrls = Utilitaire.getMappings(packageCible);
            servletContext.setAttribute("mappingUrls", mappingUrls);
            System.out.println("Mapping initialisé avec succès pour le package : " + packageCible);
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Erreur lors de l'initialisation des mappings", e);
        }
        
        if (springContext == null) {
            throw new RuntimeException(" Le conteneur Spring n'a pas pu être récupéré au démarrage. "
                    + "Vérifiez l'ordre des listeners dans le web.xml.");
        }
        Map<Class<?>,Object> controlleurSingleton= new ConcurrentHashMap<>();
        servletContext.setAttribute("controlleurSingleton", controlleurSingleton);

        Map<String,Session> mySession = new ConcurrentHashMap<>();
        servletContext.setAttribute("springContext", springContext);
        servletContext.setAttribute("session", mySession);
        System.out.println("Conteneur Spring lié à 'springContext' avec succès !");
    }
}
