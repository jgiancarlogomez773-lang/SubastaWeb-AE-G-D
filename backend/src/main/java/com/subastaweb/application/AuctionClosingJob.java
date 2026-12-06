package com.subastaweb.application;

import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** T3-14: job que cierra las subastas ACTIVA vencidas usando la hora del servidor. */
@Component
public class AuctionClosingJob {

    private static final Logger log = LoggerFactory.getLogger(AuctionClosingJob.class);

    private final AuctionClosingService closing;

    public AuctionClosingJob(AuctionClosingService closing) {
        this.closing = closing;
    }

    @Scheduled(fixedDelayString = "${app.closing.interval-ms:30000}")
    public void closeDueAuctions() {
        runOnce(Instant.now());
    }

    /** Una pasada del job. Devuelve cuántas subastas cerró. Un fallo en una no detiene las demás. */
    public int runOnce(Instant now) {
        List<Long> dueIds = closing.findDueAuctionIds(now);
        int closed = 0;
        for (Long id : dueIds) {
            try {
                if (closing.closeIfDue(id, now)) {
                    closed++;
                }
            } catch (RuntimeException e) {
                log.error("No se pudo cerrar la subasta {}", id, e);
            }
        }
        if (closed > 0) {
            log.info("Subastas cerradas: {}", closed);
        }
        return closed;
    }
}
