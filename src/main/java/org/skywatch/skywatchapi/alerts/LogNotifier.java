package org.skywatch.skywatchapi.alerts;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LogNotifier implements Notifier {
    private static final Logger log = LoggerFactory.getLogger(LogNotifier.class);

    @Override
    public void notify(AlertNotification n) {
        log.info("ALERT TRIGGERED ruleId={} routeId={} price={} {} observedAt={}",
                n.ruleId(), n.routeId(), n.price(), n.currency(), n.observedAt());
    }
}
