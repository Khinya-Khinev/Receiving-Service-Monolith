package com.waregang.receiving_service.receivingprocess.internal.application.ports;

import com.waregang.receiving_service.receivingprocess.internal.domain.model.ReceivedContent;

import java.util.List;

public interface ReceivedContentRepositoryPort {
    ReceivedContent save(ReceivedContent content);

    List<ReceivedContent> findAll();
}