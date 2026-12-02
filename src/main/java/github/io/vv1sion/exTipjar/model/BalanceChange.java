package github.io.vv1sion.exTipjar.model;

import java.util.concurrent.CompletableFuture;

public record BalanceChange(TipJar jar, double amount, CompletableFuture<Void> saved) {
}
