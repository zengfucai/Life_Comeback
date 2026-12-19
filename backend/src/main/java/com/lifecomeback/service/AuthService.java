package com.lifecomeback.service;

import com.lifecomeback.common.BusinessException;
import com.lifecomeback.common.Money;
import com.lifecomeback.config.GameProperties;
import com.lifecomeback.config.TokenService;
import com.lifecomeback.domain.Account;
import com.lifecomeback.domain.enums.AccountType;
import com.lifecomeback.domain.enums.TxType;
import com.lifecomeback.dto.Dtos;
import com.lifecomeback.economy.LedgerService;
import com.lifecomeback.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** 玩家注册 / 登录。新玩家初始资金由政府财政拨付（INITIAL_ENDOWMENT），不凭空创造货币。 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_]{3,20}$");

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LedgerService ledgerService;
    private final WorldBootstrapService bootstrapService;
    private final WorldQueryService worldQueryService;
    private final GameProperties props;

    @Transactional
    public Dtos.AuthResult register(String username, String password, String displayName) {
        if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
            throw new BusinessException("用户名需为 3-20 位字母、数字或下划线");
        }
        if (password == null || password.length() < 6 || password.length() > 64) {
            throw new BusinessException("密码长度需在 6-64 位之间");
        }
        String name = (displayName == null || displayName.isBlank()) ? username : displayName.trim();
        if (name.length() > 20) throw new BusinessException("昵称不能超过 20 字");
        if (accountRepository.existsByUsername(username)) {
            throw new BusinessException("用户名已被占用");
        }

        Account acc = new Account();
        acc.setUsername(username);
        acc.setPasswordHash(passwordEncoder.encode(password));
        acc.setDisplayName(name);
        acc.setType(AccountType.PLAYER);
        acc.setBalance(Money.ZERO);
        acc.setHealth(100);
        acc.setAlive(true);
        acc.setCreatedGameDay(ledgerService.currentGameDay());
        accountRepository.save(acc);

        // 初始资金：政府财政 -> 新玩家（记入账本，货币总量不变）
        BigDecimal endowment = Money.scale(props.getSeed().getPlayerInitialEndowment());
        Account gov = bootstrapService.government();
        if (gov.getBalance().compareTo(endowment) < 0) {
            throw new BusinessException("政府财政资金不足，暂时无法发放新居民初始资金");
        }
        ledgerService.transfer(gov.getId(), acc.getId(), endowment, TxType.INITIAL_ENDOWMENT, "新居民初始资金");

        String token = tokenService.issue(acc.getId());
        return new Dtos.AuthResult(token, worldQueryService.getMe(acc.getId()));
    }

    @Transactional(readOnly = true)
    public Dtos.AuthResult login(String username, String password) {
        Account acc = accountRepository.findByUsername(username == null ? "" : username)
                .orElseThrow(() -> new BusinessException("用户名或密码错误"));
        if (acc.getType() != AccountType.PLAYER) {
            throw new BusinessException("该账户不是玩家账户");
        }
        if (acc.getPasswordHash() == null || !passwordEncoder.matches(password == null ? "" : password, acc.getPasswordHash())) {
            throw new BusinessException("用户名或密码错误");
        }
        String token = tokenService.issue(acc.getId());
        return new Dtos.AuthResult(token, worldQueryService.getMe(acc.getId()));
    }
}