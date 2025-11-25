package com.bupt.ticket.terminal.api;

import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.terminal.service.TerminalServiceImpl;
import com.bupt.ticket.terminal.config.TerminalConfig;

/**
 * 终端服务代理
 */
public class TerminalServiceProxy {
    private static TerminalService instance;

    public static TerminalService getInstance() {
        if (instance == null) {
            if (TerminalConfig.useMockMode()) {
                instance = new MockTerminalService();
            } else {
                instance = new TerminalServiceImpl();
            }
        }
        return instance;
    }
}